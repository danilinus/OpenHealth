package com.example.openhealth.data.registry

import com.example.openhealth.domain.ProfileKind
import com.example.openhealth.domain.BuiltinRecordTypes
import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.data.local.HealthDatabase
import com.example.openhealth.data.local.LocalHealthRepository
import com.example.openhealth.domain.Profile
import com.example.openhealth.domain.ProfileColorMode
import com.example.openhealth.domain.Sex
import com.example.openhealth.domain.StorageMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.util.UUID

@Entity(tableName = "profiles")
data class ProfileEntity(
	@PrimaryKey val id: String,
	val name: String,
	val storageMode: StorageMode,
	val serverUrl: String?,
	val createdAt: Long,
	val updatedAt: Long,
	val deleted: Boolean,
	val avatarPath: String?,
	val lastOpenedAt: Long?,
	@ColumnInfo(defaultValue = "'UNSPECIFIED'") val sex: Sex = Sex.UNSPECIFIED,
	@ColumnInfo(defaultValue = "'APP'") val colorMode: ProfileColorMode = ProfileColorMode.APP,
	val colorSeed: Int? = null,
	@ColumnInfo(defaultValue = "'HUMAN'") val kind: ProfileKind = ProfileKind.HUMAN,
	/** Дата рождения, ISO `yyyy-MM-dd`. */
	val birthDate: String? = null,
	/** Предполагаемая дата родов, ISO `yyyy-MM-dd`. */
	val pregnancyDue: String? = null,
)

@Dao
interface ProfileDao {
	@Query("SELECT * FROM profiles WHERE deleted = 0 ORDER BY createdAt")
	fun observeAll(): Flow<List<ProfileEntity>>

	@Query("SELECT * FROM profiles WHERE id = :id AND deleted = 0")
	fun observe(id: String): Flow<ProfileEntity?>

	/** Последний открытый профиль; `null`, если ни один ещё не открывали. */
	@Query("SELECT * FROM profiles WHERE deleted = 0 AND lastOpenedAt IS NOT NULL ORDER BY lastOpenedAt DESC LIMIT 1")
	fun observeLastOpened(): Flow<ProfileEntity?>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsert(item: ProfileEntity)

	@Query("UPDATE profiles SET lastOpenedAt = :now, updatedAt = :now WHERE id = :id AND deleted = 0")
	suspend fun markOpened(id: String, now: Long)

	@Query("UPDATE profiles SET sex = :sex, updatedAt = :now WHERE id = :id AND deleted = 0")
	suspend fun setSex(id: String, sex: Sex, now: Long)

	@Query("UPDATE profiles SET birthDate = :birth, pregnancyDue = :due, updatedAt = :now WHERE id = :id AND deleted = 0")
	suspend fun setBody(id: String, birth: String?, due: String?, now: Long)

	@Query("UPDATE profiles SET kind = :kind, updatedAt = :now WHERE id = :id AND deleted = 0")
	suspend fun setKind(id: String, kind: ProfileKind, now: Long)

	@Query("UPDATE profiles SET colorMode = :mode, colorSeed = :seed, updatedAt = :now WHERE id = :id AND deleted = 0")
	suspend fun setColors(id: String, mode: ProfileColorMode, seed: Int?, now: Long)

	@Query("UPDATE profiles SET avatarPath = :path, updatedAt = :now WHERE id = :id AND deleted = 0")
	suspend fun setAvatar(id: String, path: String?, now: Long)
}

/**
 * Список профилей (`registry.db`). Данные каждого профиля — в отдельном файле [HealthDatabase].
 * Версия 2: аватар и время последнего открытия.
 */
@Database(entities = [ProfileEntity::class], version = 6, exportSchema = true)
abstract class RegistryDatabase : RoomDatabase() {
	abstract fun dao(): ProfileDao

	companion object {
		/** 5→6: дата рождения и предполагаемая дата родов — для норм анализов по возрасту и сроку беременности. */
		val MIGRATION_5_6 = object : Migration(5, 6) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE profiles ADD COLUMN birthDate TEXT")
				connection.execSQL("ALTER TABLE profiles ADD COLUMN pregnancyDue TEXT")
			}
		}

		/** 4→5: чей профиль — человека или животного. */
		val MIGRATION_4_5 = object : Migration(4, 5) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE profiles ADD COLUMN kind TEXT NOT NULL DEFAULT 'HUMAN'")
			}
		}

		/** 3→4: цвета интерфейса профиля (режим и исходный цвет). */
		val MIGRATION_3_4 = object : Migration(3, 4) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE profiles ADD COLUMN colorMode TEXT NOT NULL DEFAULT 'APP'")
				connection.execSQL("ALTER TABLE profiles ADD COLUMN colorSeed INTEGER")
			}
		}

		/** 2→3: пол профиля (для женского — симптомы и цикл). */
		val MIGRATION_2_3 = object : Migration(2, 3) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE profiles ADD COLUMN sex TEXT NOT NULL DEFAULT 'UNSPECIFIED'")
			}
		}

		/** 1→2: аватар профиля и время последнего открытия. */
		val MIGRATION_1_2 = object : Migration(1, 2) {
			override fun migrate(connection: SQLiteConnection) {
				connection.execSQL("ALTER TABLE profiles ADD COLUMN avatarPath TEXT")
				connection.execSQL("ALTER TABLE profiles ADD COLUMN lastOpenedAt INTEGER")
			}
		}
	}
}

private fun ProfileEntity.toDomain() = Profile(
	id = id, name = name, storageMode = storageMode, serverUrl = serverUrl, avatarPath = avatarPath,
	lastOpenedAt = lastOpenedAt, sex = sex, kind = kind, colorMode = colorMode, colorSeed = colorSeed, createdAt = createdAt, updatedAt = updatedAt, deleted = deleted,
	birthDate = birthDate.toDate(), pregnancyDue = pregnancyDue.toDate(),
)

private fun String?.toDate(): java.time.LocalDate? = this?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }

/**
 * Профили приложения и открытие их баз. Удаление профиля = пометка в реестре и удаление файла базы.
 * Ручной DI: создаётся один раз в App.kt.
 */
class ProfileRegistry(private val context: Context) {
	private val registry = Room.databaseBuilder(context, RegistryDatabase::class.java, "registry.db")
		.addMigrations(RegistryDatabase.MIGRATION_1_2, RegistryDatabase.MIGRATION_2_3, RegistryDatabase.MIGRATION_3_4, RegistryDatabase.MIGRATION_4_5, RegistryDatabase.MIGRATION_5_6)
		.build()
	private val dao = registry.dao()
	private val open = HashMap<String, HealthDatabase>()

	val profiles: Flow<List<Profile>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

	fun profile(id: String): Flow<Profile?> = dao.observe(id).map { it?.toDomain() }

	/** Последний открытый профиль (по времени открытия); `null`, если ни один не открывали. */
	val lastOpened: Flow<Profile?> = dao.observeLastOpened().map { it?.toDomain() }

	suspend fun lastOpenedProfile(): Profile? = lastOpened.first()

	@Synchronized
	private fun database(id: String): HealthDatabase = open.getOrPut(id) {
		Room.databaseBuilder(context, HealthDatabase::class.java, databaseName(id))
			.addMigrations(*HealthDatabase.MIGRATIONS)
			.build()
	}

	/** Репозиторий данных профиля [id]. */
	@Synchronized
	fun repository(id: String): HealthRepository = LocalHealthRepository(database(id).dao())

	/**
	 * Создаёт профиль с новым UUID и включает стандартные виды записей (вес, давление, пульс, настроение, упражнения):
	 * лишние пользователь выключит в листе видов. Возвращает id.
	 * Профиль с REMOTE пока не создаётся: синхронизация не реализована.
	 */
	suspend fun create(name: String): String {
		val id = UUID.randomUUID().toString()
		val now = System.currentTimeMillis()
		dao.upsert(
			ProfileEntity(
				id = id, name = name.trim(), storageMode = StorageMode.LOCAL, serverUrl = null, createdAt = now, updatedAt = now,
				deleted = false, avatarPath = null, lastOpenedAt = null,
			),
		)
		val repo = repository(id)
		BuiltinRecordTypes.defaults.forEach { repo.activateTemplate(it.key) }
		return id
	}

	/**
	 * Создаёт профиль с заданным [id] (профиль, который уже есть на сервере) без стандартных видов записей: все данные
	 * приходят с сервера. Если профиль уже есть — ничего не меняется.
	 */
	suspend fun createAs(id: String, name: String, sex: Sex): String {
		if (dao.observe(id).first() != null) return id
		val now = System.currentTimeMillis()
		dao.upsert(
			ProfileEntity(
				id = id, name = name.trim(), storageMode = StorageMode.LOCAL, serverUrl = null, createdAt = now, updatedAt = now,
				deleted = false, avatarPath = null, lastOpenedAt = null, sex = sex,
			),
		)
		return id
	}

	suspend fun rename(id: String, name: String) {
		val current = dao.observe(id).first() ?: return
		dao.upsert(current.copy(name = name.trim(), updatedAt = System.currentTimeMillis()))
	}

	/** Пол профиля: от него зависят симптомы и отслеживание цикла. */
	suspend fun setSex(id: String, sex: Sex) = dao.setSex(id, sex, System.currentTimeMillis())

	/** Дата рождения и предполагаемая дата родов: от них зависят нормы анализов. */
	suspend fun setBody(id: String, birth: java.time.LocalDate?, due: java.time.LocalDate?) =
		dao.setBody(id, birth?.toString(), due?.toString(), System.currentTimeMillis())

	/** Чей профиль: человека или животного. */
	suspend fun setKind(id: String, kind: ProfileKind) = dao.setKind(id, kind, System.currentTimeMillis())

	/** Цвета интерфейса и уведомлений профиля. */
	suspend fun setColors(id: String, mode: ProfileColorMode, seed: Int?) = dao.setColors(id, mode, seed, System.currentTimeMillis())

	/** Путь к аватару в filesDir (файл копирует вызывающий код); `null` — убрать аватар. */
	suspend fun setAvatar(id: String, path: String?) = dao.setAvatar(id, path, System.currentTimeMillis())

	/** Отмечает профиль как открытый — он станет «последним» при следующем запуске. */
	suspend fun markOpened(id: String) = dao.markOpened(id, System.currentTimeMillis())

	/** Помечает профиль удалённым и удаляет файл его базы вместе с журналами SQLite. */
	suspend fun delete(id: String) {
		val current = dao.observe(id).first() ?: return
		dao.upsert(current.copy(deleted = true, updatedAt = System.currentTimeMillis()))
		synchronized(this) { open.remove(id)?.close() }
		context.deleteDatabase(databaseName(id))
	}

	private fun databaseName(id: String) = "profile_$id.db"
}
