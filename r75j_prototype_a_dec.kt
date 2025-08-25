Kotlin
import kotlinx.coroutines.*
import org.jetbrains.exposed.sql.*
import org.jetbrains.exposed.sql.transactions.*
import kotlin.system.measureTimeMillis

// Define database connection
object Database : ThreadLocal<Transaction> by ThreadLocal.withInitial {
    transaction ->
    val db = Database.connect(
        url = "jdbc:postgresql://localhost:5432/mydb",
        driver = "org.postgresql.Driver",
        user = "myuser",
        password = "mypass"
    )
    transaction.db = db
}

// Define API service monitor
class ApiServiceMonitor(private val serviceUrl: String) {
    private val db: DatabaseConnection by lazy { Database.connect() }

    suspend fun checkApiStatus(): Boolean {
        val response = khttp.get(serviceUrl)
        return response.statusCode == 200
    }

    fun saveApiStatus(status: Boolean) {
        transaction {
            val apiStatus = ApiStatusEntity.new {
                apiUrl = serviceUrl
                status = status
            }
        }
    }
}

// Define API status data class
data class ApiStatus(val apiUrl: String, val status: Boolean)

// Define API status entity
object ApiStatusEntity : Table("api_status") {
    val apiUrl = text("api_url")
    val status = bool("status")

    override val primaryKey = PrimaryKey(apiUrl)
}

// Define API status repository
object ApiStatusRepository {
    fun getAllApiStatus(): List<ApiStatus> {
        val result = transaction {
            ApiStatusEntity.selectAll().map {
                ApiStatus(it[ApiStatusEntity.apiUrl], it[ApiStatusEntity.status])
            }
        }
        return result
    }
}

// Define API service monitor runner
object ApiServiceMonitorRunner {
    fun run(apiServices: List<ApiService>) = runBlocking {
        val monitors = apiServices.map { ApiServiceMonitor(it.url) }
        val statusList = monitors.map {
            async {
                val status = it.checkApiStatus()
                it.saveApiStatus(status)
                status
            }
        }.awaitAll()
        statusList.forEach { println("API Status: $it") }
    }
}

// Define API service data class
data class ApiService(val url: String)

fun main() {
    val apiServices = listOf(
        ApiService("https://api1.example.com"),
        ApiService("https://api2.example.com"),
        ApiService("https://api3.example.com")
    )

    val time = measureTimeMillis {
        ApiServiceMonitorRunner.run(apiServices)
    }

    println("Total time taken: $time ms")
}