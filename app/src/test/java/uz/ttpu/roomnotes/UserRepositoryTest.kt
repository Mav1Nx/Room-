package uz.ttpu.roomnotes

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import uz.ttpu.roomnotes.data.local.UserDao
import uz.ttpu.roomnotes.data.local.UserEntity
import uz.ttpu.roomnotes.data.remote.GitHubService
import uz.ttpu.roomnotes.data.repository.UserRepository

/** In-memory UserDao: the "database" survives between the two repository instances (two launches). */
private class FakeUserDao : UserDao {
    val table = MutableStateFlow<List<UserEntity>>(emptyList())
    override fun observeAll(): Flow<List<UserEntity>> = table
    override suspend fun insertAll(users: List<UserEntity>) {
        table.value = (table.value + users).distinctBy { it.id }.sortedBy { it.login }
    }
    override suspend fun deleteAll() {
        table.value = emptyList()
    }
}

/** Q29: offline-first with MockWebServer. */
class UserRepositoryTest {

    private lateinit var server: MockWebServer
    private val dao = FakeUserDao()

    private val usersJson = """
        [{"id":1,"login":"mojombo","avatar_url":"https://a/1","type":"User"},
         {"id":2,"login":"defunkt","avatar_url":"https://a/2","html_url":"x"}]
    """.trimIndent()

    @Before
    fun setUp() {
        server = MockWebServer().also { it.start() }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun service(): GitHubService = Retrofit.Builder()
        .baseUrl(server.url("/"))
        .addConverterFactory(GsonConverterFactory.create())
        .build()
        .create(GitHubService::class.java)

    @Test
    fun first_launch_fetches_and_stores() = runTest {
        server.enqueue(MockResponse().setBody(usersJson))
        val repo = UserRepository(dao, service())

        assertTrue(repo.refresh().isSuccess)

        assertEquals(listOf("defunkt", "mojombo"), repo.users.first().map { it.login })
        assertEquals("/users?per_page=5", server.takeRequest().path)
    }

    @Test
    fun second_launch_with_server_down_shows_cache() = runTest {
        server.enqueue(MockResponse().setBody(usersJson))
        UserRepository(dao, service()).refresh()
        server.shutdown() // the server is down for the "second launch"

        val secondLaunch = UserRepository(dao, service())
        val result = secondLaunch.refresh()

        assertTrue(result.isFailure)
        assertEquals(2, secondLaunch.users.first().size)
    }

    @Test
    fun refresh_with_404_leaves_cache_unchanged() = runTest {
        server.enqueue(MockResponse().setBody(usersJson))
        server.enqueue(MockResponse().setResponseCode(404))
        val repo = UserRepository(dao, service())
        repo.refresh()
        val before = repo.users.first()

        val result = repo.refresh()

        assertTrue(result.isFailure)
        assertEquals(before, repo.users.first())
    }
}
