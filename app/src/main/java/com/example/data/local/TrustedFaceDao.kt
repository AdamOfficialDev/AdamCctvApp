package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TrustedFaceDao {

    @Query("SELECT * FROM trusted_faces ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<TrustedFace>>

    @Query("SELECT * FROM trusted_faces WHERE enabled = 1")
    suspend fun getAllEnabled(): List<TrustedFace>

    @Query("SELECT * FROM trusted_faces WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TrustedFace?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(face: TrustedFace): Long

    @Query("UPDATE trusted_faces SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("UPDATE trusted_faces SET name = :name WHERE id = :id")
    suspend fun updateName(id: Long, name: String)

    @Query("DELETE FROM trusted_faces WHERE id = :id")
    suspend fun deleteById(id: Long)
}
