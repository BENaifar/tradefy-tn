package tn.esprit.pi5eme.learning.coop;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ConflictException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.catalog.MarketScenarioCatalog;
import tn.esprit.pi5eme.learning.catalog.PriceEngine;
import tn.esprit.pi5eme.learning.catalog.ScenarioScoringEngine;
import tn.esprit.pi5eme.learning.coop.CoopDtos.PlayerDto;
import tn.esprit.pi5eme.learning.coop.CoopDuelDtos.CoopDuelStateDto;
import tn.esprit.pi5eme.learning.coop.CoopDuelDtos.DuelFinalStepSummaryDto;
import tn.esprit.pi5eme.learning.coop.CoopDuelDtos.DuelTeamPublicDto;
import tn.esprit.pi5eme.learning.coop.CoopDuelDtos.OpenDuelSummaryDto;
import tn.esprit.pi5eme.learning.coop.CoopDuelMatch.DuelStatus;
import tn.esprit.pi5eme.learning.coop.TradingRoom.RoomStatus;
import tn.esprit.pi5eme.learning.entity.ScenarioSessionDecision;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
@Slf4j
public class CoopDuelService implements TradingRoomService.DuelLifecycleObserver {

    private static final int MAX_SHARED_PRICE_HISTORY = 60;
    private static final int MAX_DUEL_SAFETY_TICKS = 180;
    private static final BigDecimal DUEL_PASSIVITY_PENALTY = new BigDecimal("15.00");

    private final TradingRoomService roomService;
    private final SimpMessagingTemplate messagingTemplate;
    private final SecureRandom secureRandom = new SecureRandom();

    private final ConcurrentHashMap<String, CoopDuelMatch> duels = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, String> codeToDuel = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, String> userActiveDuel = new ConcurrentHashMap<>();

    @Value("${app.coop.live-tick-enabled:true}")
    private boolean liveTickEnabled = true;

    @Value("${app.coop.room-timeout-minutes:60}")
    private long duelTimeoutMinutes = 60;

    public CoopDuelService(TradingRoomService roomService, SimpMessagingTemplate messagingTemplate) {
        this.roomService = roomService;
        this.messagingTemplate = messagingTemplate;
        this.roomService.setDuelObserver(this);
    }

    // ==================== CRÉATION & INSCRIPTION AU DUEL ====================

    public CoopDuelStateDto createDuel(User creator, String scenarioCode) {
        if (roomService.isUserActiveInAnyRoom(creator.getId()) || findActiveDuelForUser(creator.getId()).isPresent()) {
            throw new ConflictException("Vous participez déjà à une session CO-OP ou à un Duel actif. Quittez-la avant d'en créer un nouveau.");
        }

        String resolvedCode = (scenarioCode == null || scenarioCode.isBlank()) ? "COOP_FLASH_CRASH" : scenarioCode.trim();
        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(resolvedCode)
                .orElseThrow(() -> new ResourceNotFoundException("Scénario introuvable : " + resolvedCode));

        String duelId = "DUEL-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
        String inviteCode = generateUniqueDuelCode();
        long sharedSeed = System.currentTimeMillis() + secureRandom.nextInt(500000);

        BigDecimal openingPrice = PriceEngine.computeTickPrice(sharedSeed, def.getBasePrice(), def.getTickVolatility(), 1);
        List<BigDecimal> initialPrices = new ArrayList<>(
                PriceEngine.generateRecentTicks(sharedSeed, def.getBasePrice(), def.getTickVolatility(), 1, 5));

        TradingRoom roomA = roomService.createDuelTeamRoom(creator, def, sharedSeed, duelId, "A", openingPrice, initialPrices);
        TradingRoom roomB = roomService.createDuelTeamRoom(null, def, sharedSeed, duelId, "B", openingPrice, initialPrices);

        String hostPseudo = roomA.getPlayer1Pseudo();
        CoopDuelMatch duel = new CoopDuelMatch(
                duelId,
                inviteCode,
                def.getCode(),
                def.getTitle(),
                def.getPrimaryAsset(),
                sharedSeed,
                def.getInitialCapital(),
                openingPrice,
                def.getTickVolatility() != null ? def.getTickVolatility() : new BigDecimal("0.0030"),
                roomA.getRoomId(),
                roomB.getRoomId(),
                creator.getId(),
                hostPseudo
        );
        duel.setRecentPrices(new ArrayList<>(initialPrices));

        duels.put(duelId, duel);
        codeToDuel.put(inviteCode, duelId);
        userActiveDuel.put(creator.getId(), duelId);

        log.info("[DUEL 2v2] Duel créé {} (code={}) par userId={} (Équipe A={}, Équipe B={})",
                duelId, inviteCode, creator.getId(), roomA.getRoomId(), roomB.getRoomId());
        return toDto(duel, "DUEL_CREATED", creator.getId());
    }

    public List<OpenDuelSummaryDto> listOpenDuels(Long currentUserId) {
        return duels.values().stream()
                .filter(d -> d.getStatus() == DuelStatus.WAITING_TEAMS)
                .filter(d -> currentUserId == null || !isUserMemberOfDuel(currentUserId, d.getDuelId()))
                .sorted(Comparator.comparing(CoopDuelMatch::getCreatedAt).reversed())
                .map(d -> {
                    TradingRoom roomA = roomService.getRoomById(d.getRoomAId());
                    TradingRoom roomB = roomService.getRoomById(d.getRoomBId());
                    int countA = roomA != null ? roomA.getOccupiedCount() : 0;
                    int countB = roomB != null ? roomB.getOccupiedCount() : 0;
                    return OpenDuelSummaryDto.builder()
                            .duelId(d.getDuelId())
                            .inviteCode(d.getInviteCode())
                            .scenarioCode(d.getScenarioCode())
                            .missionName(d.getMissionName())
                            .asset(d.getAsset())
                            .hostPseudo(d.getHostPseudo())
                            .teamACount(countA)
                            .teamBCount(countB)
                            .totalPlayers(countA + countB)
                            .maxPlayers(4)
                            .status(d.getStatus().name())
                            .createdAt(d.getCreatedAt())
                            .build();
                })
                .collect(Collectors.toList());
    }

    public CoopDuelStateDto joinDuel(User joiner, String inviteCode, String preferredTeam) {
        if (inviteCode == null || inviteCode.isBlank()) {
            throw new BadRequestException("Le code d'invitation du Duel est obligatoire.");
        }
        String normalizedCode = inviteCode.trim().toUpperCase(Locale.ROOT);
        String duelId = codeToDuel.get(normalizedCode);
        if (duelId == null) {
            throw new ResourceNotFoundException("Code de Duel invalide ou duel introuvable.");
        }

        CoopDuelMatch duel = duels.get(duelId);
        if (duel == null || duel.getStatus() == DuelStatus.CANCELLED || duel.getStatus() == DuelStatus.COMPLETED) {
            throw new BadRequestException("Ce Duel 2v2 n'est plus disponible.");
        }

        synchronized (duel) {
            if (isUserMemberOfDuel(joiner.getId(), duelId)) {
                TradingRoom myRoom = findUserTeamRoom(duel, joiner.getId());
                if (myRoom != null) {
                    roomService.joinDuelTeamRoom(joiner, myRoom.getRoomId());
                }
                return toDto(duel, "PLAYER_CONNECTED", joiner.getId());
            }

            if (roomService.isUserActiveInAnyRoom(joiner.getId()) || findActiveDuelForUser(joiner.getId()).isPresent()) {
                throw new ConflictException("Vous participez déjà à une autre session CO-OP active.");
            }

            TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
            TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());
            if (roomA == null || roomB == null) {
                throw new ResourceNotFoundException("Salles du duel introuvables.");
            }
            if (roomA.isFull() && roomB.isFull()) {
                throw new ConflictException("Ce Duel 2v2 est déjà complet (4/4 joueurs).");
            }

            TradingRoom targetRoom;
            String pref = preferredTeam != null ? preferredTeam.trim().toUpperCase(Locale.ROOT) : "AUTO";
            if ("A".equals(pref)) {
                if (roomA.isFull()) throw new ConflictException("L'Équipe A est déjà complète (2/2).");
                targetRoom = roomA;
            } else if ("B".equals(pref)) {
                if (roomB.isFull()) throw new ConflictException("L'Équipe B est déjà complète (2/2).");
                targetRoom = roomB;
            } else {
                // AUTO : équilibrer les équipes (remplir B en priorité si A a déjà plus de joueurs, sinon première place libre)
                if (roomB.getOccupiedCount() < roomA.getOccupiedCount() && !roomB.isFull()) {
                    targetRoom = roomB;
                } else if (!roomA.isFull()) {
                    targetRoom = roomA;
                } else {
                    targetRoom = roomB;
                }
            }

            roomService.joinDuelTeamRoom(joiner, targetRoom.getRoomId());
            userActiveDuel.put(joiner.getId(), duelId);

            boolean bothFull = roomA.isFull() && roomB.isFull();
            duel.setStatus(bothFull ? DuelStatus.READY : DuelStatus.WAITING_TEAMS);
            duel.touch();

            broadcastPublicDuel(duel, "PLAYER_JOINED");
            return toDto(duel, "PLAYER_JOINED", joiner.getId());
        }
    }

    // ==================== READY & DÉMARRAGE SIMULTANÉ ====================

    public CoopDuelStateDto setReady(Long userId, boolean ready) {
        CoopDuelMatch duel = getActiveDuelOfUser(userId);
        roomService.setReady(userId, ready);

        synchronized (duel) {
            if (duel.getStatus() == DuelStatus.IN_PROGRESS || duel.getStatus() == DuelStatus.COMPLETED) {
                return toDto(duel, "DUEL_UPDATED", userId);
            }
            TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
            TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());
            boolean allFull = roomA != null && roomB != null && roomA.isFull() && roomB.isFull();
            boolean allReady = allFull && roomA.isAllReady() && roomB.isAllReady();

            if (allReady) {
                startDuelSimultaneously(duel, roomA, roomB);
                return toDto(duel, "DUEL_STARTED", userId);
            } else {
                duel.setStatus(allFull ? DuelStatus.READY : DuelStatus.WAITING_TEAMS);
                duel.touch();
                broadcastPublicDuel(duel, "PLAYER_READY");
                return toDto(duel, "PLAYER_READY", userId);
            }
        }
    }

    public CoopDuelStateDto startDuelManually(Long userId) {
        CoopDuelMatch duel = getActiveDuelOfUser(userId);
        synchronized (duel) {
            if (duel.getStatus() == DuelStatus.IN_PROGRESS) {
                return toDto(duel, "DUEL_STARTED", userId);
            }
            TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
            TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());
            if (roomA == null || roomB == null || !roomA.isFull() || !roomB.isFull()) {
                int count = (roomA != null ? roomA.getOccupiedCount() : 0) + (roomB != null ? roomB.getOccupiedCount() : 0);
                throw new BadRequestException("En attente des 4 participants (" + count + "/4) pour démarrer le Duel.");
            }
            if (!roomA.isAllReady() || !roomB.isAllReady()) {
                throw new BadRequestException("Les 4 joueurs des deux équipes doivent être prêts avant le lancement.");
            }
            startDuelSimultaneously(duel, roomA, roomB);
            return toDto(duel, "DUEL_STARTED", userId);
        }
    }

    private void startDuelSimultaneously(CoopDuelMatch duel, TradingRoom roomA, TradingRoom roomB) {
        MarketScenarioCatalog.ScenarioDefinition def = MarketScenarioCatalog.findByCode(duel.getScenarioCode())
                .orElseThrow(() -> new ResourceNotFoundException("Scénario introuvable : " + duel.getScenarioCode()));

        duel.setDuelTickIndex(0);
        duel.setCurrentPrice(duel.getBaseAnchorPrice());
        duel.setStartedAt(Instant.now());
        duel.setStatus(DuelStatus.IN_PROGRESS);
        duel.touch();

        roomService.startDuelTeamRoom(roomA.getRoomId(), def, duel.getBaseAnchorPrice(), duel.getRecentPrices());
        roomService.startDuelTeamRoom(roomB.getRoomId(), def, duel.getBaseAnchorPrice(), duel.getRecentPrices());

        broadcastPublicDuel(duel, "DUEL_STARTED");
        log.info("[DUEL 2v2] Duel démarré simultanément {} (seed={}, prix initial={})",
                duel.getDuelId(), duel.getSharedSeed(), duel.getBaseAnchorPrice());
    }

    // ==================== HORLOGE AUTORITAIRE PARTAGÉE DU DUEL ====================

    @Scheduled(fixedDelay = 2000)
    public void tickLiveDuels() {
        if (!liveTickEnabled) {
            return;
        }
        for (CoopDuelMatch duel : duels.values()) {
            if (duel.getStatus() == DuelStatus.IN_PROGRESS) {
                try {
                    advanceDuelTick(duel.getDuelId());
                } catch (Exception ex) {
                    log.debug("[DUEL 2v2] Erreur tick duel {}: {}", duel.getDuelId(), ex.getMessage());
                }
            }
        }
    }

    public CoopDuelStateDto advanceDuelTick(String duelId) {
        CoopDuelMatch duel = duels.get(duelId);
        if (duel == null) {
            throw new ResourceNotFoundException("Duel introuvable : " + duelId);
        }
        synchronized (duel) {
            if (duel.getStatus() != DuelStatus.IN_PROGRESS) {
                return toDto(duel, "DUEL_UPDATED", null);
            }

            int nextTick = duel.getDuelTickIndex() + 1;
            BigDecimal nextPrice = PriceEngine.computeLiveStepPrice(
                    duel.getSharedSeed(),
                    duel.getBaseAnchorPrice(),
                    duel.getTickVolatility(),
                    1,
                    nextTick
            );

            duel.setDuelTickIndex(nextTick);
            duel.setCurrentPrice(nextPrice);
            List<BigDecimal> hist = duel.getRecentPrices();
            hist.add(nextPrice);
            while (hist.size() > MAX_SHARED_PRICE_HISTORY) {
                hist.remove(0);
            }
            duel.touch();

            // Pousser le prix autoritaire unique aux deux salles encore IN_PROGRESS
            TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
            TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());

            if (roomA != null && roomA.getStatus() == RoomStatus.IN_PROGRESS) {
                roomService.applyExternalDuelTick(roomA.getRoomId(), nextTick, nextPrice, hist);
            }
            if (roomB != null && roomB.getStatus() == RoomStatus.IN_PROGRESS) {
                roomService.applyExternalDuelTick(roomB.getRoomId(), nextTick, nextPrice, hist);
            }

            if (nextTick >= MAX_DUEL_SAFETY_TICKS && duel.getStatus() == DuelStatus.IN_PROGRESS) {
                if (roomA != null && roomA.getStatus() == RoomStatus.IN_PROGRESS) {
                    roomService.forceFinishDuelRoom(roomA.getRoomId(), "Temps maximal du Duel atteint (180 ticks).", false);
                }
                if (roomB != null && roomB.getStatus() == RoomStatus.IN_PROGRESS) {
                    roomService.forceFinishDuelRoom(roomB.getRoomId(), "Temps maximal du Duel atteint (180 ticks).", false);
                }
            }

            evaluateOutcomeLocked(duel);
            String evt = duel.getStatus() == DuelStatus.COMPLETED ? "DUEL_COMPLETED" : "DUEL_TICK";
            CoopDuelStateDto publicDto = toDto(duel, evt, null);
            messagingTemplate.convertAndSend("/topic/duel/" + duel.getDuelId(), publicDto);
            return publicDto;
        }
    }

    // ==================== ABANDON, FORFAIT & LIFECYCLE OBSERVER ====================

    public void leaveDuel(Long userId) {
        String duelId = userActiveDuel.get(userId);
        if (duelId == null) {
            roomService.leaveRoom(userId);
            return;
        }
        // Déléguer d'abord au roomService : si IN_PROGRESS, l'observer onUserAbandonedInProgressRoom traitera le forfait
        roomService.leaveRoom(userId);
        userActiveDuel.remove(userId);

        CoopDuelMatch duel = duels.get(duelId);
        if (duel == null) return;
        synchronized (duel) {
            if (duel.getStatus() == DuelStatus.WAITING_TEAMS || duel.getStatus() == DuelStatus.READY) {
                TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
                TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());
                int total = (roomA != null ? roomA.getOccupiedCount() : 0) + (roomB != null ? roomB.getOccupiedCount() : 0);
                if (userId.equals(duel.getHostUserId()) || total == 0) {
                    duel.setStatus(DuelStatus.CANCELLED);
                    duel.setFinishReason("Duel annulé par l'hôte avant le démarrage.");
                    broadcastPublicDuel(duel, "DUEL_CANCELLED");
                    cleanupDuelMappings(duel);
                } else {
                    duel.setStatus(DuelStatus.WAITING_TEAMS);
                    broadcastPublicDuel(duel, "PLAYER_LEFT");
                }
            } else if (duel.getStatus() == DuelStatus.COMPLETED) {
                TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
                TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());
                boolean anyRemaining = (roomA != null && roomA.getSeats().stream().anyMatch(s -> s.getUserId() != null && s.isConnected()))
                        || (roomB != null && roomB.getSeats().stream().anyMatch(s -> s.getUserId() != null && s.isConnected()));
                if (!anyRemaining) {
                    cleanupDuelMappings(duel);
                }
            }
        }
    }

    @Override
    public void onRoomCompleted(TradingRoom room) {
        if (room == null || !room.isDuelRoom()) return;
        CoopDuelMatch duel = duels.get(room.getDuelId());
        if (duel == null) return;
        synchronized (duel) {
            evaluateOutcomeLocked(duel);
            String evt = duel.getStatus() == DuelStatus.COMPLETED ? "DUEL_COMPLETED" : "DUEL_UPDATED";
            broadcastPublicDuel(duel, evt);
        }
    }

    @Override
    public void onRoomPresenceChanged(TradingRoom room) {
        if (room == null || !room.isDuelRoom()) return;
        CoopDuelMatch duel = duels.get(room.getDuelId());
        if (duel == null) return;
        synchronized (duel) {
            broadcastPublicDuel(duel, "DUEL_UPDATED");
        }
    }

    @Override
    public void onUserAbandonedInProgressRoom(TradingRoom abandonedRoom, Long userId, String pseudo) {
        userActiveDuel.remove(userId);
        if (abandonedRoom == null || !abandonedRoom.isDuelRoom()) return;
        CoopDuelMatch duel = duels.get(abandonedRoom.getDuelId());
        if (duel == null) return;

        synchronized (duel) {
            if (duel.getStatus() != DuelStatus.IN_PROGRESS) return;
            String forfeitingTeam = abandonedRoom.getDuelTeam();
            String winner = "A".equals(forfeitingTeam) ? "TEAM_B" : "TEAM_A";
            String otherRoomId = "A".equals(forfeitingTeam) ? duel.getRoomBId() : duel.getRoomAId();

            duel.setForfeitedByTeam(forfeitingTeam);
            duel.setWinnerTeam(winner);
            duel.setStatus(DuelStatus.COMPLETED);
            duel.setCompletedAt(Instant.now());
            duel.setFinishReason("Victoire de l'Équipe " + ("TEAM_A".equals(winner) ? "A" : "B")
                    + " par forfait (" + pseudo + " — Équipe " + forfeitingTeam + " a abandonné le duel).");
            duel.setRankingSummary(duel.getFinishReason());

            roomService.forceFinishDuelRoom(otherRoomId, "Duel remporté par forfait de l'équipe adverse.", false);
            broadcastPublicDuel(duel, "DUEL_COMPLETED");
        }
    }

    // ==================== CALCUL CLASSEMENT DUEL & ÉGALITÉS ====================

    private void evaluateOutcomeLocked(CoopDuelMatch duel) {
        if (duel.getStatus() != DuelStatus.IN_PROGRESS) return;
        TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
        TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());
        if (roomA == null || roomB == null) return;
        if (roomA.getStatus() != RoomStatus.COMPLETED || roomB.getStatus() != RoomStatus.COMPLETED) {
            return;
        }

        ScenarioScoringEngine.ScoringResult srA = roomA.getScoringResult();
        ScenarioScoringEngine.ScoringResult srB = roomB.getScoringResult();
        if (srA == null || srB == null) return;

        BigDecimal penA = computePassivityPenalty(roomA);
        BigDecimal penB = computePassivityPenalty(roomB);
        BigDecimal scoreA = srA.getFinalScore().subtract(penA).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
        BigDecimal scoreB = srB.getFinalScore().subtract(penB).max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);

        duel.setTeamAPassivityPenalty(penA);
        duel.setTeamBPassivityPenalty(penB);
        duel.setTeamADuelScore(scoreA);
        duel.setTeamBDuelScore(scoreB);
        duel.setStatus(DuelStatus.COMPLETED);
        duel.setCompletedAt(Instant.now());

        int scoreCmp = scoreA.compareTo(scoreB);
        if (scoreCmp > 0) {
            duel.setWinnerTeam("TEAM_A");
            duel.setFinishReason("Victoire Équipe A (" + scoreA + "/100 vs " + scoreB + "/100).");
        } else if (scoreCmp < 0) {
            duel.setWinnerTeam("TEAM_B");
            duel.setFinishReason("Victoire Équipe B (" + scoreB + "/100 vs " + scoreA + "/100).");
        } else {
            BigDecimal pnlA = roomA.getTeamCapital().subtract(roomA.getInitialCapital()).setScale(2, RoundingMode.HALF_UP);
            BigDecimal pnlB = roomB.getTeamCapital().subtract(roomB.getInitialCapital()).setScale(2, RoundingMode.HALF_UP);
            int pnlCmp = pnlA.compareTo(pnlB);
            if (pnlCmp > 0) {
                duel.setWinnerTeam("TEAM_A");
                duel.setFinishReason("Score égal (" + scoreA + "/100) — Équipe A l'emporte au PnL net (+" + pnlA + " € vs " + pnlB + " €).");
            } else if (pnlCmp < 0) {
                duel.setWinnerTeam("TEAM_B");
                duel.setFinishReason("Score égal (" + scoreB + "/100) — Équipe B l'emporte au PnL net (" + pnlB + " € vs " + pnlA + " €).");
            } else {
                duel.setWinnerTeam("DRAW");
                duel.setFinishReason("Égalité parfaite (" + scoreA + "/100 et PnL identique " + pnlA + " €).");
            }
        }
        duel.setRankingSummary(duel.getFinishReason());
        log.info("[DUEL 2v2] Duel {} terminé : {}", duel.getDuelId(), duel.getFinishReason());
    }

    /**
     * Pénalité anti-passivité propre au mode Duel classé (n'altère pas ScenarioScoringEngine).
     * 1 ou 2 HOLD tactiques restent autorisés sans aucune pénalité ; seul un 100% HOLD sans aucune prise de position
     * sur les 3 étapes subit une pénalité de -15 pts en classement Duel.
     */
    private BigDecimal computePassivityPenalty(TradingRoom room) {
        List<ScenarioSessionDecision> decs = room.getDecisions();
        if (decs == null || decs.isEmpty()) {
            return DUEL_PASSIVITY_PENALTY;
        }
        boolean anyDirectional = decs.stream()
                .anyMatch(d -> d.getChoiceId() != null
                        && (d.getChoiceId().contains("BUY") || d.getChoiceId().contains("SHORT")));
        return anyDirectional ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP) : DUEL_PASSIVITY_PENALTY;
    }

    // ==================== QUERIES, AUTH & CLEANUP ====================

    public Optional<CoopDuelStateDto> getMyDuel(Long userId) {
        return findActiveDuelForUser(userId).map(d -> toDto(d, "DUEL_STATE", userId));
    }

    public boolean isUserMemberOfDuel(Long userId, String duelId) {
        if (userId == null || duelId == null) return false;
        CoopDuelMatch duel = duels.get(duelId);
        if (duel == null) return false;
        TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
        TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());
        return (roomA != null && roomA.isMember(userId)) || (roomB != null && roomB.isMember(userId));
    }

    public Optional<CoopDuelMatch> findActiveDuelForUser(Long userId) {
        if (userId == null) return Optional.empty();
        String duelId = userActiveDuel.get(userId);
        if (duelId == null) return Optional.empty();
        CoopDuelMatch duel = duels.get(duelId);
        if (duel == null || duel.getStatus() == DuelStatus.CANCELLED) {
            userActiveDuel.remove(userId);
            return Optional.empty();
        }
        return Optional.of(duel);
    }

    private CoopDuelMatch getActiveDuelOfUser(Long userId) {
        return findActiveDuelForUser(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Vous ne participez à aucun Duel 2v2 actif."));
    }

    private TradingRoom findUserTeamRoom(CoopDuelMatch duel, Long userId) {
        TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
        if (roomA != null && roomA.isMember(userId)) return roomA;
        TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());
        if (roomB != null && roomB.isMember(userId)) return roomB;
        return null;
    }

    @Scheduled(fixedDelay = 300000)
    public void cleanupExpiredDuels() {
        long timeout = duelTimeoutMinutes > 0 ? duelTimeoutMinutes : 60;
        Instant cutoff = Instant.now().minus(timeout, ChronoUnit.MINUTES);
        List<CoopDuelMatch> expired = new ArrayList<>();
        for (CoopDuelMatch duel : duels.values()) {
            if (duel.getLastActivity().isBefore(cutoff)) {
                expired.add(duel);
            }
        }
        for (CoopDuelMatch duel : expired) {
            cleanupDuelMappings(duel);
        }
    }

    private void cleanupDuelMappings(CoopDuelMatch duel) {
        codeToDuel.remove(duel.getInviteCode());
        duels.remove(duel.getDuelId());
        TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
        if (roomA != null) {
            roomA.getSeats().stream().map(TradingRoom.RoomSeat::getUserId).filter(Objects::nonNull).forEach(userActiveDuel::remove);
            roomService.cleanupDuelTeamRoom(roomA.getRoomId());
        }
        TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());
        if (roomB != null) {
            roomB.getSeats().stream().map(TradingRoom.RoomSeat::getUserId).filter(Objects::nonNull).forEach(userActiveDuel::remove);
            roomService.cleanupDuelTeamRoom(roomB.getRoomId());
        }
    }

    private void broadcastPublicDuel(CoopDuelMatch duel, String eventType) {
        CoopDuelStateDto publicDto = toDto(duel, eventType, null);
        messagingTemplate.convertAndSend("/topic/duel/" + duel.getDuelId(), publicDto);
    }

    private CoopDuelStateDto toDto(CoopDuelMatch duel, String eventType, Long viewerUserId) {
        TradingRoom roomA = roomService.getRoomById(duel.getRoomAId());
        TradingRoom roomB = roomService.getRoomById(duel.getRoomBId());
        boolean revealFinals = duel.getStatus() == DuelStatus.COMPLETED;

        String myTeam = null;
        String myRoomId = null;
        if (viewerUserId != null) {
            if (roomA != null && roomA.isMember(viewerUserId)) {
                myTeam = "A";
                myRoomId = roomA.getRoomId();
            } else if (roomB != null && roomB.isMember(viewerUserId)) {
                myTeam = "B";
                myRoomId = roomB.getRoomId();
            }
        }

        return CoopDuelStateDto.builder()
                .eventType(eventType)
                .duelId(duel.getDuelId())
                .inviteCode(duel.getInviteCode())
                .status(duel.getStatus().name())
                .scenarioCode(duel.getScenarioCode())
                .missionName(duel.getMissionName())
                .asset(duel.getAsset())
                .sharedSeed(duel.getSharedSeed())
                .initialCapital(duel.getInitialCapital())
                .duelTickIndex(duel.getDuelTickIndex())
                .currentPrice(duel.getCurrentPrice())
                .recentPrices(duel.getRecentPrices() != null ? List.copyOf(duel.getRecentPrices()) : List.of())
                .myTeam(myTeam)
                .myRoomId(myRoomId)
                .teamA(toPublicTeamDto("A", "Équipe A", roomA, duel.getTeamADuelScore(), duel.getTeamAPassivityPenalty(), revealFinals))
                .teamB(toPublicTeamDto("B", "Équipe B", roomB, duel.getTeamBDuelScore(), duel.getTeamBPassivityPenalty(), revealFinals))
                .winnerTeam(duel.getWinnerTeam())
                .finishReason(duel.getFinishReason())
                .forfeitedByTeam(duel.getForfeitedByTeam())
                .rankingSummary(duel.getRankingSummary())
                .ephemeralRankingNotice(CoopDuelDtos.EPHEMERAL_RANKING_NOTICE)
                .startedAt(duel.getStartedAt())
                .completedAt(duel.getCompletedAt())
                .timestamp(Instant.now())
                .build();
    }

    private DuelTeamPublicDto toPublicTeamDto(
            String teamCode,
            String label,
            TradingRoom room,
            BigDecimal duelAdjustedScore,
            BigDecimal passivityPenalty,
            boolean revealFinals) {
        if (room == null) {
            return DuelTeamPublicDto.builder()
                    .teamCode(teamCode)
                    .teamLabel(label)
                    .players(List.of())
                    .maxPlayers(2)
                    .roomStatus("CANCELLED")
                    .build();
        }
        List<PlayerDto> players = room.getSeats().stream()
                .filter(s -> s.getUserId() != null)
                .map(s -> PlayerDto.builder()
                        .seatIndex(s.getSeatIndex())
                        .userId(s.getUserId())
                        .pseudo(s.getPseudo())
                        .role(s.getRole().name())
                        .ready(s.isReady())
                        .connected(s.isConnected())
                        .build())
                .collect(Collectors.toList());
        int readyCount = (int) players.stream().filter(PlayerDto::isReady).count();

        DuelTeamPublicDto.DuelTeamPublicDtoBuilder b = DuelTeamPublicDto.builder()
                .teamCode(teamCode)
                .teamLabel(label)
                .players(players)
                .readyCount(readyCount)
                .maxPlayers(2)
                .roomStatus(room.getStatus().name())
                .currentStep(room.getCurrentStep())
                .totalSteps(room.getTotalSteps())
                .teamCapital(room.getTeamCapital())
                .currentDrawdownPercent(room.getCurrentDrawdownPercent())
                .hasOpenPosition(room.getActivePosition() != null && "OPEN".equals(room.getActivePosition().getStatus()))
                .completedDecisionsCount(room.getDecisionHistory().size());

        if (revealFinals) {
            ScenarioScoringEngine.ScoringResult sr = room.getScoringResult();
            if (sr != null) {
                b.baseScore(sr.getFinalScore())
                        .duelAdjustedScore(duelAdjustedScore != null ? duelAdjustedScore : sr.getFinalScore())
                        .passivityPenalty(passivityPenalty != null ? passivityPenalty : BigDecimal.ZERO)
                        .disciplineScore(sr.getDisciplineScore())
                        .riskManagementScore(sr.getRiskManagementScore())
                        .pnlScore(sr.getPnlScore())
                        .profitLoss(sr.getProfitLoss());
            }
            List<DuelFinalStepSummaryDto> steps = room.getDecisionHistory().stream()
                    .map(h -> DuelFinalStepSummaryDto.builder()
                            .stepIndex(h.getStepIndex())
                            .action(h.getAction())
                            .stepPnl(h.getStepPnl())
                            .ruleMet(h.isRuleMet())
                            .outcomeLabel(h.getRiskManagerDecision())
                            .build())
                    .collect(Collectors.toList());
            b.finalStepSummaries(steps);
        }
        return b.build();
    }

    private String generateUniqueDuelCode() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        for (int attempt = 0; attempt < 20; attempt++) {
            StringBuilder sb = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                sb.append(chars.charAt(secureRandom.nextInt(chars.length())));
            }
            String code = sb.toString();
            if (!codeToDuel.containsKey(code)) {
                return code;
            }
        }
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase();
    }
}
