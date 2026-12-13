package io.github.pextiosdev.dominion.persistence;

/** Applies migrations without starting a server. Used by deployments and by CI to check the built JAR. */
public final class MigrateMain {
    private MigrateMain() {
    }

    public static void main(String[] args) {
        String url = env("DOMINION_DB_URL", "jdbc:postgresql://localhost:5432/dominion");
        String user = env("DOMINION_DB_USER", "dominion");
        String password = env("DOMINION_DB_PASSWORD", "");
        try (Database database = Database.open(url, user, password, 2)) {
            System.out.println("Migrations applied: " + database.migrate());
        }
    }

    private static String env(String name, String fallback) {
        String value = System.getenv(name);
        return value == null || value.isBlank() ? fallback : value;
    }
}
