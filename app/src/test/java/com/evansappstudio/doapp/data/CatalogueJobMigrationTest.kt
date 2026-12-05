package com.evansappstudio.doapp.data

import com.evansappstudio.doapp.backup.JsonValue
import com.evansappstudio.doapp.backup.obj
import com.evansappstudio.doapp.backup.parseJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

// Spec 17 section E: version 5 to 6 adds reminder.catalogueJob. Backfill rule: a row is a
// catalogue job when its source is CATALOGUE (renaming did not exist before this build).
class CatalogueJobMigrationTest {
    @Test
    fun catalogueRowsAreBackfilledAndEveryOtherRowStaysOwn() {
        withVersion5 { connection ->
            insertV5(connection, "uuid-1", "Test the smoke alarm", "CATALOGUE")
            insertV5(connection, "uuid-2", "Milk", "USER")
            insertV5(connection, "uuid-3", "Call the dentist", "AGENT")
            insertV5(connection, "uuid-4", "Bins", "SHARE")
            connection.createStatement().use { statement -> CatalogueJobSchema.V5_TO_V6.forEach { statement.execute(it) } }

            val flags = LinkedHashMap<String, Int>()
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT uuid, title, source, catalogueJob FROM reminder ORDER BY id").use { rows ->
                    while (rows.next()) flags[rows.getString("uuid")] = rows.getInt("catalogueJob")
                }
            }
            assertEquals(mapOf("uuid-1" to 1, "uuid-2" to 0, "uuid-3" to 0, "uuid-4" to 0), flags)
            // Rows written after the migration without the column default to own Dos.
            insertV5(connection, "uuid-5", "New", "USER")
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT catalogueJob FROM reminder WHERE uuid = 'uuid-5'").use { rows ->
                    assertTrue(rows.next())
                    assertEquals(0, rows.getInt(1))
                }
            }
        }
    }

    @Test
    fun schema6IsExportedAndMatchesTheMigration() {
        val schema = parseJson(projectFile("schemas/com.evansappstudio.doapp.data.AppDatabase/6.json").readText()).obj()
        val database = schema.fields["database"]!!.obj()
        assertEquals(6L, (database.fields["version"] as JsonValue.Num).value)
        val entities = (database.fields["entities"] as JsonValue.Arr).items.map { it.obj() }
        val tables = entities.associateBy { (it.fields["tableName"] as JsonValue.Str).value }
        val reminderColumns = columns(tables.getValue("reminder"))
        assertEquals(Column("INTEGER", true, "0"), reminderColumns["catalogueJob"])
        withVersion5 { connection ->
            connection.createStatement().use { statement -> CatalogueJobSchema.V5_TO_V6.forEach { statement.execute(it) } }
            assertEquals(reminderColumns, pragmaColumns(connection, "reminder"))
        }
    }

    @Test
    fun theVersion6MigrationIsStillRegisteredAndTheDatabaseHasMoved() {
        val database = projectFile("src/main/java/com/evansappstudio/doapp/data/AppDatabase.kt").readText()
        assertTrue(database.contains("version = 7"))
        val container = projectFile("src/main/java/com/evansappstudio/doapp/AppContainer.kt").readText()
        assertTrue(container.contains("MIGRATION_5_6"))
        assertEquals(5, MIGRATION_5_6.startVersion)
        assertEquals(6, MIGRATION_5_6.endVersion)
        assertFalse(CatalogueJobSchema.BACKFILL.contains("title"))
    }

    private data class Column(val type: String, val notNull: Boolean, val default: String?)

    private fun columns(entity: JsonValue.Obj): Map<String, Column> {
        return (entity.fields["fields"] as JsonValue.Arr).items.map { it.obj() }.associate { field ->
            val name = (field.fields["columnName"] as JsonValue.Str).value
            val type = (field.fields["affinity"] as JsonValue.Str).value
            val notNull = (field.fields["notNull"] as? JsonValue.Bool)?.value ?: false
            val default = (field.fields["defaultValue"] as? JsonValue.Str)?.value
            name to Column(type, notNull, default)
        }
    }

    private fun pragmaColumns(connection: Connection, table: String): Map<String, Column> {
        val result = LinkedHashMap<String, Column>()
        connection.createStatement().use { statement ->
            statement.executeQuery("PRAGMA table_info($table)").use { rows ->
                while (rows.next()) {
                    result[rows.getString("name")] = Column(
                        type = rows.getString("type"),
                        notNull = rows.getInt("notnull") == 1 || rows.getInt("pk") == 1,
                        default = rows.getString("dflt_value"),
                    )
                }
            }
        }
        return result
    }

    private fun withVersion5(block: (Connection) -> Unit) {
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(RepeatSchema.V1_CREATE)
                RepeatSchema.V1_TO_V2.forEach { statement.execute(it) }
                statement.execute(AlertSchema.V2_TO_V3)
                statement.execute(UuidSchema.ADD_COLUMN)
                MetaSchema.V4_TO_V5.forEach { statement.execute(it) }
            }
            block(connection)
        }
    }

    private fun insertV5(connection: Connection, uuid: String, title: String, source: String) {
        connection.prepareStatement(
            "INSERT INTO reminder (uuid, title, dueAt, nagMinutes, isDone, doneAt, createdAt, alertLevel, source) " +
                "VALUES (?, ?, 1700000000000, 5, 0, NULL, 1699000000000, 'STANDARD', ?)",
        ).use { insert ->
            insert.setString(1, uuid)
            insert.setString(2, title)
            insert.setString(3, source)
            insert.executeUpdate()
        }
    }

    private fun projectFile(relative: String): File {
        val candidates = listOf(File(relative), File("app/$relative"))
        return candidates.firstOrNull { it.isFile } ?: error("missing $relative from ${File(".").absolutePath}")
    }
}
