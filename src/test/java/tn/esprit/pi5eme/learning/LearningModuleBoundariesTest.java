package tn.esprit.pi5eme.learning;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class LearningModuleBoundariesTest {
    private static final Path SOURCE = Path.of("src/main/java/tn/esprit/pi5eme/learning");
    private static final Set<String> ALLOWED = Set.of(
            "tn.esprit.pi5eme.entity.User", "tn.esprit.pi5eme.repository.UserRepository",
            "tn.esprit.pi5eme.exception.BadRequestException", "tn.esprit.pi5eme.exception.ResourceNotFoundException",
            "tn.esprit.pi5eme.exception.ConflictException", "tn.esprit.pi5eme.dto.ApiResponse",
            "tn.esprit.pi5eme.dto.ApiErrorResponse");

    @Test
    void learningImportsOnlyApprovedProjectTypes() throws Exception {
        List<String> violations = new ArrayList<>();
        try (Stream<Path> files = Files.walk(SOURCE)) {
            files.filter(p -> p.toString().endsWith(".java")).forEach(file -> {
                try {
                    Matcher matcher = Pattern.compile("(?m)^\\s*import\\s+(static\\s+)?(tn\\.esprit\\.pi5eme\\.[\\w.]+)\\s*;")
                            .matcher(Files.readString(file));
                    while (matcher.find()) {
                        String imported = matcher.group(2);
                        if (!imported.startsWith("tn.esprit.pi5eme.learning.") && !ALLOWED.contains(imported))
                            violations.add(file + " -> " + imported);
                    }
                } catch (Exception e) { throw new RuntimeException(e); }
            });
        }
        assertTrue(violations.isEmpty(), "Dépendances inter-modules interdites : " + violations);
    }

    @Test
    void learningTablesAndRoutesStayInsideTheirNamespaces() throws Exception {
        List<String> violations = new ArrayList<>();
        int entities = 0;
        int userRelations = 0;
        try (Stream<Path> files = Files.walk(SOURCE)) {
            for (Path file : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String source = Files.readString(file);
                if (file.getParent().endsWith("entity")) {
                    entities += count(source, "@Entity\\b");
                    userRelations += count(source, "private\\s+User\\s+\\w+\\s*;");
                    checkTableNames(source, "@Table", violations, file);
                    checkTableNames(source, "@CollectionTable", violations, file);
                    checkTableNames(source, "@JoinTable", violations, file);
                }
                if (file.getParent().endsWith("controller")) checkRoutes(source, violations, file);
            }
        }
        assertEquals(8, entities, "Learning doit exposer exactement huit entités JPA");
        assertEquals(3, userRelations, "Learning doit garder exactement trois relations directes vers User");
        assertTrue(violations.isEmpty(), "Tables ou routes hors frontière : " + violations);
    }

    @Test
    void adminDemoPageLinksToTheCurrentStudentRoute() throws Exception {
        String adminPage = Files.readString(Path.of("src/main/resources/static/admin.html"));
        assertTrue(adminPage.contains("/api/learning/ui/dashboard"));
        assertFalse(adminPage.contains("/api/auth/dashboard"));
    }

    private static void checkTableNames(String source, String annotation, List<String> violations, Path file) {
        Matcher matcher = Pattern.compile("@" + annotation + "\\s*\\([\\s\\S]{0,700}?name\\s*=\\s*\"([^\"]+)\"").matcher(source);
        while (matcher.find()) if (!matcher.group(1).startsWith("learning_")) violations.add(file + " table " + matcher.group(1));
    }

    private static void checkRoutes(String source, List<String> violations, Path file) {
        Matcher baseMatcher = Pattern.compile("@RequestMapping\\s*\\(\\s*\"([^\"]+)\"").matcher(source);
        String base = baseMatcher.find() ? baseMatcher.group(1) : "";
        Matcher routes = Pattern.compile("@(Get|Post|Put|Patch|Delete|Request)Mapping\\s*\\(([\\s\\S]{0,180}?)\\)").matcher(source);
        while (routes.find()) {
            Matcher path = Pattern.compile("\"(/[^\"]*)\"").matcher(routes.group(2));
            while (path.find()) {
                String value = path.group(1);
                String full = value.startsWith("/api/") ? value : base + value;
                if (!(full.startsWith("/api/learning") || full.startsWith("/api/admin/learning"))) violations.add(file + " route " + full);
            }
        }
    }

    private static int count(String source, String regex) {
        Matcher matcher = Pattern.compile(regex).matcher(source);
        int result = 0;
        while (matcher.find()) result++;
        return result;
    }
}
