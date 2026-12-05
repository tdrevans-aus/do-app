package com.evansappstudio.doapp.data

import com.evansappstudio.doapp.backup.JsonValue
import com.evansappstudio.doapp.backup.obj
import com.evansappstudio.doapp.backup.parseJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

// Spec 19: version 6 to 7 adds reminder.photoName (null for every existing row).
class PhotoMigrationTest {
    @Test
    fun existingRowsGetNoPhotoAndNewRowsCanHaveOne() {
        withVersion6 { connection ->
            insert(connection, "uuid-1", "Milk")
            connection.createStatement().use { statement -> PhotoSchema.V6_TO_V7.forEach { statement.execute(it) } }
            connection.createStatement().use { statement ->
                statement.executeQuery("SELECT photoName FROM reminder WHERE uuid = 'uuid-1'").use { rows ->
                    assertTrue(rows.next())
                    assertNull(rows.getString(1))
                }
                statement.execute("UPDATE reminder SET photoName = 'abc.jpg' WHERE uuid = 'uuid-1'")
                statement.executeQuery("SELECT photoName FROM reminder WHERE uuid = 'uuid-1'").use { rows ->
                    assertTrue(rows.next())
                    assertEquals("abc.jpg", rows.getString(1))
                }
            }
        }
    }

    @Test
    fun schema7IsExportedAndMatchesTheMigration() {
        val schema = parseJson(projectFile("schemas/com.evansappstudio.doapp.data.AppDatabase/7.json").readText()).obj()
        val database = schema.fields["database"]!!.obj()
        assertEquals(7L, (database.fields["version"] as JsonValue.Num).value)
        val entities = (database.fields["entities"] as JsonValue.Arr).items.map { it.obj() }
        val reminder = entities.first { (it.fields["tableName"] as JsonValue.Str).value == "reminder" }
        val fields = (reminder.fields["fields"] as JsonValue.Arr).items.map { it.obj() }
        val photo = fields.first { (it.fields["columnName"] as JsonValue.Str).value == "photoName" }
        assertEquals("TEXT", (photo.fields["affinity"] as JsonValue.Str).value)
        assertTrue(photo.fields["notNull"] != JsonValue.Bool(true))
        withVersion6 { connection ->
            connection.createStatement().use { statement -> PhotoSchema.V6_TO_V7.forEach { statement.execute(it) } }
            connection.createStatement().use { statement ->
                statement.executeQuery("PRAGMA table_info(reminder)").use { rows ->
                    var found = false
                    while (rows.next()) {
                        if (rows.getString("name") == "photoName") {
                            found = true
                            assertEquals("TEXT", rows.getString("type"))
                            assertEquals(0, rows.getInt("notnull"))
                        }
                    }
                    assertTrue(found)
                }
            }
        }
    }

    @Test
    fun theDatabaseIsVersion7AndTheContainerRegistersTheMigration() {
        val database = projectFile("src/main/java/com/evansappstudio/doapp/data/AppDatabase.kt").readText()
        assertTrue(database.contains("version = 7"))
        val container = projectFile("src/main/java/com/evansappstudio/doapp/AppContainer.kt").readText()
        assertTrue(container.contains("MIGRATION_6_7"))
        assertTrue(container.contains("MIGRATION_5_6"))
        assertEquals(6, MIGRATION_6_7.startVersion)
        assertEquals(7, MIGRATION_6_7.endVersion)
    }

    private fun withVersion6(block: (Connection) -> Unit) {
        Class.forName("org.sqlite.JDBC")
        DriverManager.getConnection("jdbc:sqlite::memory:").use { connection ->
            connection.createStatement().use { statement ->
                statement.execute(RepeatSchema.V1_CREATE)
                RepeatSchema.V1_TO_V2.forEach { statement.execute(it) }
                statement.execute(AlertSchema.V2_TO_V3)
                statement.execute(UuidSchema.ADD_COLUMN)
                MetaSchema.V4_TO_V5.forEach { statement.execute(it) }
                CatalogueJobSchema.V5_TO_V6.forEach { statement.execute(it) }
            }
            block(connection)
        }
    }

    private fun insert(connection: Connection, uuid: String, title: String) {
        connection.prepareStatement(
            "INSERT INTO reminder (uuid, title, dueAt, nagMinutes, isDone, doneAt, createdAt, alertLevel, source) " +
                "VALUES (?, ?, 1700000000000, 5, 0, NULL, 1699000000000, 'STANDARD', 'USER')",
        ).use { insert ->
            insert.setString(1, uuid)
            insert.setString(2, title)
            insert.executeUpdate()
        }
    }

    private fun projectFile(relative: String): File {
        val candidates = listOf(File(relative), File("app/$relative"))
        return candidates.firstOrNull { it.isFile } ?: error("missing $relative from ${File(".").absolutePath}")
    }
}
