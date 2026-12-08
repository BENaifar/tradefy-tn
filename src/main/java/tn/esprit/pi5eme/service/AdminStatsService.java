package tn.esprit.pi5eme.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Statistiques d'usage du module actuariat, tous utilisateurs confondus (écran admin). Comptages seulement :
 * aucune donnée personnelle n'est renvoyée.
 */
@Service
public class AdminStatsService {

    @PersistenceContext
    private EntityManager em;

    private final ObjectMapper mapper;

    public AdminStatsService(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    @Transactional(readOnly = true)
    public JsonNode construire() {
        ObjectNode out = mapper.createObjectNode();
        out.put("genereLe", LocalDateTime.now().toString());
        Set<Long> utilisateurs = new HashSet<>();

        ObjectNode sim = bloc(out, "simulationsPrime", "ActuarialSimulation", utilisateurs);
        regrouper(sim.putObject("parStrategie"), "select s.strategie, count(s) from ActuarialSimulation s group by s.strategie");
        regrouper(sim.putObject("versionsModele"), "select s.modelVersion, count(s) from ActuarialSimulation s group by s.modelVersion");

        ObjectNode prov = bloc(out, "provisionnements", "ReserveSimulation", utilisateurs);
        regrouper(prov.putObject("parMethode"), "select r.methode, count(r) from ReserveSimulation r group by r.methode");

        ObjectNode pf = bloc(out, "portefeuilles", "InsurancePortfolio", utilisateurs);
        Number contrats = (Number) em.createQuery("select coalesce(sum(p.nbContrats), 0) from InsurancePortfolio p").getSingleResult();
        pf.put("contratsSimules", contrats.longValue());

        ObjectNode inv = bloc(out, "reservesInvesties", "ReserveInvestment", utilisateurs);
        Number montant = (Number) em.createQuery("select coalesce(sum(i.montantEur), 0) from ReserveInvestment i").getSingleResult();
        inv.put("montantInvestiEur", Math.round(montant.doubleValue() * 100.0) / 100.0);

        out.put("utilisateursActifs", utilisateurs.size());
        return out;
    }

    /** total, nombre d'utilisateurs distincts, dernière activité ; ajoute les ids au set des utilisateurs actifs. */
    private ObjectNode bloc(ObjectNode parent, String nom, String entite, Set<Long> utilisateurs) {
        ObjectNode n = parent.putObject(nom);
        Long total = em.createQuery("select count(e) from " + entite + " e", Long.class).getSingleResult();
        List<Long> ids = em.createQuery("select distinct e.user.id from " + entite + " e", Long.class).getResultList();
        Object derniere = em.createQuery("select max(e.createdAt) from " + entite + " e").getSingleResult();
        utilisateurs.addAll(ids);
        n.put("total", total);
        n.put("utilisateurs", ids.size());
        if (derniere != null) n.put("derniere", String.valueOf(derniere)); else n.putNull("derniere");
        return n;
    }

    private void regrouper(ObjectNode cible, String jpql) {
        List<Object[]> lignes = em.createQuery(jpql, Object[].class).getResultList();
        for (Object[] l : lignes) {
            cible.put(l[0] == null ? "NON_DEFINIE" : String.valueOf(l[0]), ((Number) l[1]).longValue());
        }
    }
}
