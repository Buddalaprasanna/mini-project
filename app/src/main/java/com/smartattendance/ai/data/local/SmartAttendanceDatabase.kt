package com.smartattendance.ai.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.smartattendance.ai.data.local.dao.AttendanceDao
import com.smartattendance.ai.data.local.dao.StudentDao
import com.smartattendance.ai.data.local.dao.TeacherDao
import com.smartattendance.ai.data.local.entities.AttendanceRecordEntity
import com.smartattendance.ai.data.local.entities.AttendanceSessionEntity
import com.smartattendance.ai.data.local.entities.AttendanceStatus
import com.smartattendance.ai.data.local.entities.FaceEmbeddingEntity
import com.smartattendance.ai.data.local.entities.RecognitionStatus
import com.smartattendance.ai.data.local.entities.SessionStatus
import com.smartattendance.ai.data.local.entities.StudentEntity
import com.smartattendance.ai.data.local.entities.TeacherEntity
import com.smartattendance.ai.data.local.entities.TeacherFaceEmbeddingEntity

class AttendanceTypeConverters {
    @TypeConverter
    fun fromSessionStatus(value: SessionStatus): String = value.name

    @TypeConverter
    fun toSessionStatus(value: String): SessionStatus = SessionStatus.valueOf(value)

    @TypeConverter
    fun fromRecognitionStatus(value: RecognitionStatus): String = value.name

    @TypeConverter
    fun toRecognitionStatus(value: String): RecognitionStatus = RecognitionStatus.valueOf(value)

    @TypeConverter
    fun fromAttendanceStatus(value: AttendanceStatus): String = value.name

    @TypeConverter
    fun toAttendanceStatus(value: String): AttendanceStatus = AttendanceStatus.valueOf(value)
}

@Database(
    entities = [
        StudentEntity::class,
        FaceEmbeddingEntity::class,
        TeacherEntity::class,
        TeacherFaceEmbeddingEntity::class,
        AttendanceSessionEntity::class,
        AttendanceRecordEntity::class
    ],
    version = 2,
    exportSchema = true
)
@TypeConverters(AttendanceTypeConverters::class)
abstract class SmartAttendanceDatabase : RoomDatabase() {
    abstract fun studentDao(): StudentDao
    abstract fun teacherDao(): TeacherDao
    abstract fun attendanceDao(): AttendanceDao

    companion object {
        @Volatile
        private var INSTANCE: SmartAttendanceDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `teachers` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `teacherCode` TEXT NOT NULL,
                        `name` TEXT NOT NULL,
                        `department` TEXT NOT NULL,
                        `designation` TEXT NOT NULL,
                        `subjects` TEXT NOT NULL,
                        `thumbnailPath` TEXT,
                        `consentGiven` INTEGER NOT NULL,
                        `consentTimestamp` INTEGER NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_teachers_teacherCode` ON `teachers` (`teacherCode`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_teachers_department` ON `teachers` (`department`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `teacher_face_embeddings` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `teacherId` INTEGER NOT NULL,
                        `encryptedEmbedding` BLOB NOT NULL,
                        `dimension` INTEGER NOT NULL,
                        `qualityScore` REAL NOT NULL,
                        `createdAt` INTEGER NOT NULL,
                        FOREIGN KEY(`teacherId`) REFERENCES `teachers`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_teacher_face_embeddings_teacherId` ON `teacher_face_embeddings` (`teacherId`)")

                db.execSQL("ALTER TABLE `attendance_sessions` ADD COLUMN `teacherId` INTEGER")
                db.execSQL("ALTER TABLE `attendance_sessions` ADD COLUMN `teacherCode` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `attendance_sessions` ADD COLUMN `teacherName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `attendance_sessions` ADD COLUMN `subject` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `attendance_sessions` ADD COLUMN `teacherVerifiedByFace` INTEGER NOT NULL DEFAULT 0")

                db.execSQL("ALTER TABLE `attendance_records` ADD COLUMN `teacherCode` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `attendance_records` ADD COLUMN `teacherName` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `attendance_records` ADD COLUMN `subject` TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): SmartAttendanceDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SmartAttendanceDatabase::class.java,
                    "smart_attendance.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
