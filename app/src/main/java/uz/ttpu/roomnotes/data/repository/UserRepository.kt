package uz.ttpu.roomnotes.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import retrofit2.HttpException
import uz.ttpu.roomnotes.data.local.UserDao
import uz.ttpu.roomnotes.data.local.UserEntity
import uz.ttpu.roomnotes.data.remote.GitHubService
import uz.ttpu.roomnotes.data.remote.UserDto
import java.io.IOException

data class User(val id: Long, val login: String, val avatarUrl: String?)

/**
 * Q29 — offline-first: the UI only ever reads Room. refresh() fetches from the network and
 * replaces the cached table in one transaction; on failure the cache stays as it was.
 */
class UserRepository(
    private val dao: UserDao,
    private val service: GitHubService,
) {
    val users: Flow<List<User>> = dao.observeAll().map { list -> list.map { it.toUser() } }

    suspend fun refresh(): Result<Unit> = try {
        val fresh = service.users(perPage = 5)
        dao.replaceAll(fresh.map { it.toEntity() })
        Result.success(Unit)
    } catch (e: IOException) {
        Result.failure(e)
    } catch (e: HttpException) {
        Result.failure(e)
    }
}

private fun UserEntity.toUser() = User(id, login, avatarUrl)
private fun UserDto.toEntity() = UserEntity(id, login, avatarUrl)
