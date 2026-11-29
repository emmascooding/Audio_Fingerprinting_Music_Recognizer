package db;

import org.junit.jupiter.api.Test;

import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Proves the Liquibase changelog creates the schema AND that its rollback block works. */
class SchemaMigrationIT {

    @Test
    void updateThenRollbackThenUpdateAgain() throws Exception {
        TestDatabase.dropEverything();

        TestDatabase.update();
        try (Connection c = TestDatabase.open()) {
            assertTrue(TestDatabase.tableExists(c, "songs"), "songs after update");
            assertTrue(TestDatabase.tableExists(c, "fingerprints"), "fingerprints after update");
        }

        TestDatabase.rollback(1);
        try (Connection c = TestDatabase.open()) {
            assertFalse(TestDatabase.tableExists(c, "songs"), "songs after rollback");
            assertFalse(TestDatabase.tableExists(c, "fingerprints"), "fingerprints after rollback");
        }

        TestDatabase.update();
        try (Connection c = TestDatabase.open()) {
            assertTrue(TestDatabase.tableExists(c, "songs"), "songs after second update");
        }
    }
}
