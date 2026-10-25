package com.example.openhealth.data.registry

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.openhealth.data.HealthRepository
import com.example.openhealth.data.local.LocalHealthRepository
import com.example.openhealth.data.local.HealthDatabase
import com.example.openhealth.domain.BuiltinRecordTypes
import com.example.openhealth.domain.Profile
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
)

@Dao
interface ProfileDao {
	@Query("SELECT * FROM profiles WHERE deleted = 0 ORDER BY createdAt")
	fun observeAll(): Flow<List<ProfileEntity>>

	@Query("SELECT * FROM profiles WHERE id = :id AND deleted = 0")
	fun observe(id: String): Flow<ProfileEntity?>

	@Insert(onConflict = OnConflictStrategy.REPLACE)
	suspend fun upsert(item: ProfileEntity)
}

/** Список профилей (`registry.db`). Данные каждого профиля — в отдельном файле [HealthDatabase]. */
@Database(entities = [ProfileEntity::class], version = 1, exportSchema = true)
abstract class RegistryDatabase : RoomDatabase() {
	abstract fun dao(): ProfileDao
}

private fun ProfileEntity.toDomain() = Profile(id, name, storageMode, serverUrl, createdAt, updatedAt, deleted)

/**
 * Профили приложения и открытие их баз. Удаление профиля = пометка в реестре и удаление файла базы.
 * Ручной DI: создаётся один раз в App.kt.
 */
class ProfileRegistry(private val context: Context) {
	private val registry = Room.databaseBuilder(context, RegistryDatabase::class.java, "registry.db").build()
	private val dao = registry.dao()
	private val open = HashMap<String, HealthDatabase>()

	val profiles: Flow<List<Profile>> = dao.observeAll().map { list -> list.map { it.toDomain() } }

	fun profile(id: String): Flow<Profile?> = dao.observe(id).map { it?.toDomain() }

	@Synchronized
	private fun database(id: String): HealthDatabase = open.getOrPut(id) {
		Room.databaseBuilder(context, HealthDatabase::class.java, databaseName(id)).build()
	}

	/** Репозиторий данных профиля [id]. */
	@Synchronized
	fun repository(id: String): HealthRepository = LocalHealthRepository(database(id).dao())

	/**
	 * Создаёт профиль с новым UUID и встроенными видами записей. Возвращает id.
	 * Профиль с REMOTE пока не создаётся: синхронизация не реализована.
	 */
	suspend fun create(name: String): String {
		val id = UUID.randomUUID().toString()
		val now = System.currentTimeMillis()
		dao.upsert(ProfileEntity(id, name.trim(), StorageMode.LOCAL, null, now, now, deleted = false))
		val repository = repository(id)
		BuiltinRecordTypes.create(newId = { UUID.randomUUID().toString() }, now = now).forEach { repository.saveRecordType(it) }
		return id
	}

	suspend fun rename(id: String, name: String) {
		val current = dao.observe(id).first() ?: return
		dao.upsert(current.copy(name = name.trim(), updatedAt = System.currentTimeMillis()))
	}

	/** Помечает профиль удалённым и удаляет файл его базы вместе с журналами SQLite. */
	suspend fun delete(id: String) {
		val current = dao.observe(id).first() ?: return
		dao.upsert(current.copy(deleted = true, updatedAt = System.currentTimeMillis()))
		synchronized(this) { open.remove(id)?.close() }
		context.deleteDatabase(databaseName(id))
	}

	private fun databaseName(id: String) = "profile_$id.db"
}
