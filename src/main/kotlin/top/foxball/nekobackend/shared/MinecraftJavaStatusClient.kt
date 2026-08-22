package top.foxball.nekobackend.shared

import com.alibaba.fastjson2.JSON
import com.alibaba.fastjson2.JSONArray
import com.alibaba.fastjson2.JSONObject
import org.springframework.stereotype.Service
import java.io.*
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.time.Duration
import java.util.*
import java.util.concurrent.ThreadLocalRandom
import javax.naming.Context
import javax.naming.NamingException
import javax.naming.directory.DirContext
import javax.naming.directory.InitialDirContext

data class MinecraftJavaServerStatus(
    val requestedHost: String,
    val connectHost: String,
    val port: Int,
    val srvResolved: Boolean,
    val srvRecord: SrvRecord?,
    val versionName: String?,
    val protocol: Int?,
    val motdText: String?,
    val motdRaw: String?,
    val onlinePlayers: Int?,
    val maxPlayers: Int?,
    val samplePlayers: List<MinecraftJavaPlayerSample>,
    val latencyMillis: Long,
    val favicon: String?,
    val rawJson: String,
) {
    init {
        require(latencyMillis >= 0) { "latencyMillis must not be negative" }
        normalizeHost(requestedHost)
        normalizeHost(connectHost)
        normalizePort(port)
    }
}

data class MinecraftJavaPlayerSample(
    val id: String?,
    val name: String?,
)

data class SrvRecord(
    val priority: Int,
    val weight: Int,
    val port: Int,
    val target: String,
) {
    init {
        require(priority >= 0) { "priority must not be negative" }
        require(weight >= 0) { "weight must not be negative" }
        normalizePort(port)
        normalizeHost(target)
    }
}

fun interface SrvResolver {
    @Throws(NamingException::class)
    fun resolve(domain: String): SrvRecord?
}

@Service
class MinecraftJavaStatusClient(
    timeout: Duration,
    private val protocolVersion: Int,
    private val srvResolver: SrvResolver,
    // 仅供进程内测试连接本机假服务器；生产构造器始终使用默认 false。
    private val allowPrivateAddresses: Boolean = false,
) {
    private val connectTimeoutMillis: Int = timeout.toTimeoutMillis()
    private val readTimeoutMillis: Int = connectTimeoutMillis

    constructor() : this(DEFAULT_TIMEOUT, DEFAULT_PROTOCOL_VERSION, JndiSrvResolver())

    constructor(timeout: Duration) : this(timeout, DEFAULT_PROTOCOL_VERSION, JndiSrvResolver())

    @Throws(IOException::class)
    fun query(address: String): MinecraftJavaServerStatus {
        val serverAddress = ServerAddress.parse(address)
        return query(serverAddress.host, serverAddress.port)
    }

    @Throws(IOException::class)
    fun query(host: String, port: Int): MinecraftJavaServerStatus {
        val serverAddress = ServerAddress(host = host, port = port, portExplicit = true)
        return queryResolved(
            ResolvedServerAddress(
                handshakeHost = serverAddress.host,
                connectHost = serverAddress.host,
                port = serverAddress.port,
                srvResolved = false,
                srvRecord = null,
            )
        )
    }

    @Throws(IOException::class)
    fun queryWithSrv(domain: String): MinecraftJavaServerStatus {
        val serverAddress = ServerAddress.parse(domain)
        if (serverAddress.portExplicit) {
            return query(serverAddress.host, serverAddress.port)
        }

        return queryResolved(resolveSrvOrDefault(serverAddress.host))
    }

    @Throws(IOException::class)
    fun queryAuto(addressOrDomain: String): MinecraftJavaServerStatus {
        val serverAddress = ServerAddress.parse(addressOrDomain)
        if (serverAddress.portExplicit) {
            return query(serverAddress.host, serverAddress.port)
        }

        return queryWithSrv(serverAddress.host)
    }

    private fun queryResolved(resolvedAddress: ResolvedServerAddress): MinecraftJavaServerStatus {
        val targetHost = resolvedAddress.connectHost
        val resolvedIp = try {
            InetAddress.getByName(targetHost)
        } catch (ex: Exception) {
            throw IOException("无法解析服务端域名/地址：$targetHost", ex)
        }

        if (!allowPrivateAddresses && isPrivateOrLocalAddress(resolvedIp)) {
            // 不把解析出的内网 IP 回显给客户端，避免被当作内网测绘 oracle；
            // 具体地址只留在服务端日志侧排查（如需可在此打 debug 日志）。
            throw IOException("禁止连接内网或本地保留地址")
        }

        Socket().use { socket ->
            socket.connect(
                InetSocketAddress(resolvedIp, resolvedAddress.port),
                connectTimeoutMillis,
            )
            socket.soTimeout = readTimeoutMillis

            val input = socket.getInputStream()
            val output = socket.getOutputStream()

            writePacket(output) { packet ->
                packet.writeVarInt(0x00)
                packet.writeVarInt(protocolVersion)
                packet.writeMinecraftString(resolvedAddress.handshakeHost)
                packet.writeShort(resolvedAddress.port)
                packet.writeVarInt(1)
            }

            writePacket(output) { packet ->
                packet.writeVarInt(0x00)
            }

            input.readVarInt()
            val statusPacketId = input.readVarInt()
            if (statusPacketId != 0x00) {
                throw IOException("Unexpected status packet id: $statusPacketId")
            }

            val statusJson = input.readMinecraftString()

            val pingPayload = System.nanoTime()
            val pingStartedAt = System.nanoTime()
            writePacket(output) { packet ->
                packet.writeVarInt(0x01)
                packet.writeLong(pingPayload)
            }

            input.readVarInt()
            val pongPacketId = input.readVarInt()
            if (pongPacketId != 0x01) {
                throw IOException("Unexpected pong packet id: $pongPacketId")
            }

            val pongPayload = DataInputStream(input).readLong()
            if (pongPayload != pingPayload) {
                throw IOException("Unexpected pong payload")
            }
            val latencyMillis = Duration.ofNanos(System.nanoTime() - pingStartedAt).toMillis()

            return parseStatus(statusJson, resolvedAddress, latencyMillis)
        }
    }

    private fun resolveSrvOrDefault(domain: String): ResolvedServerAddress {
        val srvRecord = try {
            srvResolver.resolve(domain)
        } catch (ex: NamingException) {
            throw IOException("Failed to resolve Minecraft SRV record for $domain", ex)
        }

        if (srvRecord == null) {
            return ResolvedServerAddress(
                handshakeHost = domain,
                connectHost = domain,
                port = DEFAULT_PORT,
                srvResolved = false,
                srvRecord = null,
            )
        }

        return ResolvedServerAddress(
            handshakeHost = domain,
            connectHost = srvRecord.target,
            port = srvRecord.port,
            srvResolved = true,
            srvRecord = srvRecord,
        )
    }

    private fun parseStatus(
        statusJson: String,
        resolvedAddress: ResolvedServerAddress,
        latencyMillis: Long,
    ): MinecraftJavaServerStatus {
        val root = JSON.parseObject(statusJson)
        val version = root.getJSONObject("version")
        val players = root.getJSONObject("players")
        val description = root["description"]
        val samplePlayers = players
            ?.getJSONArray("sample")
            ?.mapNotNull { player ->
                (player as? JSONObject)?.let {
                    MinecraftJavaPlayerSample(
                        id = it.getString("id"),
                        name = it.getString("name"),
                    )
                }
            }
            .orEmpty()

        return MinecraftJavaServerStatus(
            requestedHost = resolvedAddress.handshakeHost,
            connectHost = resolvedAddress.connectHost,
            port = resolvedAddress.port,
            srvResolved = resolvedAddress.srvResolved,
            srvRecord = resolvedAddress.srvRecord,
            versionName = version?.getString("name"),
            protocol = version?.getInteger("protocol"),
            motdText = description?.let(::flattenTextComponent),
            motdRaw = description?.let(JSON::toJSONString),
            onlinePlayers = players?.getInteger("online"),
            maxPlayers = players?.getInteger("max"),
            samplePlayers = samplePlayers,
            latencyMillis = latencyMillis,
            favicon = root.getString("favicon"),
            rawJson = statusJson,
        )
    }

    private data class ServerAddress(
        val host: String,
        val port: Int,
        val portExplicit: Boolean,
    ) {
        init {
            normalizeHost(host)
            normalizePort(port)
        }

        companion object {
            fun parse(address: String): ServerAddress {
                val value = address.trim()
                require(value.isNotBlank()) { "address must not be blank" }

                if (value.startsWith("[")) {
                    val closingIndex = value.indexOf(']')
                    require(closingIndex >= 0) { "invalid IPv6 address" }

                    val host = value.substring(1, closingIndex)
                    val rest = value.substring(closingIndex + 1)
                    if (rest.isBlank()) {
                        return ServerAddress(host = host, port = DEFAULT_PORT, portExplicit = false)
                    }
                    require(rest.startsWith(":")) { "invalid address" }
                    return ServerAddress(host = host, port = parsePort(rest.substring(1)), portExplicit = true)
                }

                val firstColon = value.indexOf(':')
                val lastColon = value.lastIndexOf(':')
                if (firstColon > -1 && firstColon == lastColon) {
                    return ServerAddress(
                        host = value.substring(0, firstColon),
                        port = parsePort(value.substring(firstColon + 1)),
                        portExplicit = true,
                    )
                }

                return ServerAddress(host = value, port = DEFAULT_PORT, portExplicit = false)
            }

            private fun parsePort(value: String): Int {
                return try {
                    normalizePort(value.toInt())
                } catch (ex: NumberFormatException) {
                    throw IllegalArgumentException("invalid port: $value", ex)
                }
            }
        }
    }

    private data class ResolvedServerAddress(
        val handshakeHost: String,
        val connectHost: String,
        val port: Int,
        val srvResolved: Boolean,
        val srvRecord: SrvRecord?,
    ) {
        init {
            normalizeHost(handshakeHost)
            normalizeHost(connectHost)
            normalizePort(port)
        }
    }

    private class JndiSrvResolver : SrvResolver {
        override fun resolve(domain: String): SrvRecord? {
            val normalizedDomain = normalizeHost(domain)
            val env = Hashtable<String, String>()
            env[Context.INITIAL_CONTEXT_FACTORY] = "com.sun.jndi.dns.DnsContextFactory"

            var context: DirContext? = null
            return try {
                context = InitialDirContext(env)
                val attributes = context.getAttributes("$SRV_PREFIX$normalizedDomain", arrayOf("SRV"))
                val attribute = attributes.get("SRV") ?: return null
                if (attribute.size() == 0) {
                    return null
                }

                val records = (0 until attribute.size())
                    .map { parseSrvRecord(attribute.get(it).toString()) }

                chooseSrvRecord(records)
            } catch (ex: NamingException) {
                null
            } finally {
                try {
                    context?.close()
                } catch (ignored: NamingException) {
                    // Resolver falls back to the default port when SRV lookup is unavailable.
                }
            }
        }

        private fun parseSrvRecord(value: String): SrvRecord {
            val parts = value.trim().split(Regex("\\s+"))
            require(parts.size == 4) { "invalid SRV record: $value" }

            return SrvRecord(
                priority = parts[0].toInt(),
                weight = parts[1].toInt(),
                port = parts[2].toInt(),
                target = normalizeHost(parts[3]),
            )
        }

        private fun chooseSrvRecord(records: List<SrvRecord>): SrvRecord? {
            if (records.isEmpty()) {
                return null
            }

            val bestPriority = records.minOf { it.priority }
            val candidates = records.filter { it.priority == bestPriority }
            val totalWeight = candidates.sumOf { it.weight }

            if (totalWeight <= 0) {
                return candidates[ThreadLocalRandom.current().nextInt(candidates.size)]
            }

            val selectedWeight = ThreadLocalRandom.current().nextInt(totalWeight)
            var currentWeight = 0
            for (candidate in candidates) {
                currentWeight += candidate.weight
                if (selectedWeight < currentWeight) {
                    return candidate
                }
            }

            return candidates.last()
        }
    }

    private companion object {
        private const val DEFAULT_PORT = 25565
        private const val DEFAULT_PROTOCOL_VERSION = 760
        private const val SRV_PREFIX = "_minecraft._tcp."
        private val DEFAULT_TIMEOUT: Duration = Duration.ofSeconds(5)
    }
}

private fun flattenTextComponent(value: Any?): String {
    return when (value) {
        null -> ""
        is String -> value
        is JSONArray -> value.joinToString(separator = "") { flattenTextComponent(it) }
        is JSONObject -> buildString {
            value.getString("text")?.let(::append)
            value["extra"]?.let { append(flattenTextComponent(it)) }
        }

        else -> value.toString()
    }
}

private fun writePacket(output: OutputStream, writer: (DataOutputStream) -> Unit) {
    val packetBuffer = ByteArrayOutputStream()
    val packet = DataOutputStream(packetBuffer)
    writer(packet)

    val packetBytes = packetBuffer.toByteArray()
    val dataOutput = DataOutputStream(output)
    dataOutput.writeVarInt(packetBytes.size)
    dataOutput.write(packetBytes)
    dataOutput.flush()
}

private fun DataOutputStream.writeMinecraftString(value: String) {
    val bytes = value.toByteArray(Charsets.UTF_8)
    writeVarInt(bytes.size)
    write(bytes)
}

private fun InputStream.readMinecraftString(): String {
    val length = readVarInt()
    val bytes = readNBytes(length)
    if (bytes.size != length) {
        throw EOFException("Unexpected end of Minecraft string")
    }
    return String(bytes, Charsets.UTF_8)
}

private fun DataOutputStream.writeVarInt(source: Int) {
    var value = source
    while ((value and 0xFFFFFF80.toInt()) != 0) {
        writeByte((value and 0x7F) or 0x80)
        value = value ushr 7
    }
    writeByte(value)
}

private fun InputStream.readVarInt(): Int {
    var readCount = 0
    var result = 0

    while (true) {
        val read = read()
        if (read == -1) {
            throw EOFException("Unexpected end of VarInt")
        }

        val value = read and 0x7F
        result = result or (value shl (7 * readCount))
        readCount++

        if (readCount > 5) {
            throw IOException("VarInt is too big")
        }
        if ((read and 0x80) == 0) {
            return result
        }
    }
}

private fun Duration.toTimeoutMillis(): Int {
    require(!isZero && !isNegative) { "timeout must be positive" }

    val millis = toMillis()
    require(millis > 0) { "timeout must be at least 1 millisecond" }
    require(millis <= Int.MAX_VALUE) { "timeout is too large" }
    return millis.toInt()
}

private fun isPrivateOrLocalAddress(address: InetAddress): Boolean {
    if (address.isLoopbackAddress || address.isSiteLocalAddress || address.isLinkLocalAddress || address.isAnyLocalAddress || address.isMulticastAddress) {
        return true
    }
    val ipBytes = address.address
    if (ipBytes.size == 4) {
        val b0 = ipBytes[0].toInt() and 0xFF
        val b1 = ipBytes[1].toInt() and 0xFF
        // 10.0.0.0/8
        if (b0 == 10) return true
        // 172.16.0.0/12
        if (b0 == 172 && b1 in 16..31) return true
        // 192.168.0.0/16
        if (b0 == 192 && b1 == 168) return true
        // 127.0.0.0/8
        if (b0 == 127) return true
        // 169.254.0.0/16 (Link local / AWS metadata 169.254.169.254)
        if (b0 == 169 && b1 == 254) return true
        // 0.0.0.0/8
        if (b0 == 0) return true
        // 100.64.0.0/10 (Carrier-grade NAT)
        if (b0 == 100 && (b1 in 64..127)) return true
    } else if (ipBytes.size == 16) {
        val b0 = ipBytes[0].toInt() and 0xFF
        val b1 = ipBytes[1].toInt() and 0xFF
        // IPv6 唯一本地地址 fc00::/7（InetAddress.isSiteLocalAddress 只覆盖已废弃的 fec0::/10）
        if (b0 == 0xFC || b0 == 0xFD) return true
        // IPv4-mapped IPv6（::ffff:a.b.c.d）按内网 IPv4 处理
        val isV4Mapped = (0 until 10).all { ipBytes[it].toInt() == 0 } &&
                ipBytes[10].toInt() == 0xFF && ipBytes[11].toInt() == 0xFF
        if (isV4Mapped) {
            val v4b0 = ipBytes[12].toInt() and 0xFF
            val v4b1 = ipBytes[13].toInt() and 0xFF
            if (v4b0 == 10 || v4b0 == 127 || v4b0 == 0) return true
            if (v4b0 == 172 && v4b1 in 16..31) return true
            if (v4b0 == 192 && v4b1 == 168) return true
            if (v4b0 == 169 && v4b1 == 254) return true
            if (v4b0 == 100 && v4b1 in 64..127) return true
        }
    }
    return false
}

private fun normalizeHost(value: String): String {
    val host = value.trim().removeSuffix(".")
    require(host.isNotBlank()) { "host must not be blank" }
    return host
}

private fun normalizePort(value: Int): Int {
    require(value in 1..65535) { "port must be between 1 and 65535" }
    return value
}
