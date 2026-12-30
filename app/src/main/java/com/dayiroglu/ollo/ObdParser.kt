package com.dayiroglu.ollo

/** Reads the text an ELM327 adapter answers with, sent with echo, spaces and headers off. */
object ObdParser {
    private fun lines(reply: String) = reply.split('\r', '\n')
        .map { it.replace(" ", "").replace(">", "").uppercase() }
        .filter { it.isNotEmpty() }

    private fun hex(line: String) = line.all { it in '0'..'9' || it in 'A'..'F' }

    private fun bytes(data: String) = data.chunked(2).filter { it.length == 2 }.map { it.toInt(16) }

    /** The data bytes of a live value, such as pid "0C"; null when the car did not give it. */
    fun value(reply: String, pid: String, size: Int): List<Int>? {
        val head = "41$pid"
        val line = lines(reply).firstOrNull { hex(it) && it.startsWith(head) && it.length >= head.length + size * 2 }
            ?: return null
        return bytes(line.substring(head.length, head.length + size * 2))
    }

    fun speed(reply: String) = value(reply, "0D", 1)?.get(0)
    fun rpm(reply: String) = value(reply, "0C", 2)?.let { (it[0] * 256 + it[1]) / 4 }
    fun coolant(reply: String) = value(reply, "05", 1)?.let { it[0] - 40 }

    /** The adapter's own reading of the supply, such as "12.6V". */
    fun volts(reply: String) = lines(reply).firstNotNullOfOrNull {
        if (it.endsWith("V")) it.dropLast(1).toFloatOrNull() else null
    }

    /** From the answer to ATDPN: protocols 6 and up are CAN. */
    fun isCan(reply: String) = lines(reply).lastOrNull()?.lastOrNull()?.let { it in '6'..'9' || it in 'A'..'C' } == true

    /** Stored fault codes from the answer to mode 03; null when the answer makes no sense. */
    fun codes(reply: String, can: Boolean): List<String>? {
        val all = lines(reply)
        // A long CAN answer comes as a byte count and numbered pieces.
        val pieces = all.filter { it.length > 2 && it[1] == ':' }
        val messages = if (pieces.isNotEmpty()) {
            val length = all.firstOrNull { it.length == 3 && hex(it) }?.toInt(16)
            val joined = pieces.joinToString("") { it.substring(2) }
            listOf(if (length == null) joined else joined.take(length * 2))
        } else all.filter { hex(it) }
        val answers = messages.filter { it.startsWith("43") }
        if (answers.isEmpty()) return if (all.any { it == "NODATA" }) emptyList() else null
        val codes = LinkedHashSet<String>()
        for (answer in answers) {
            var data = bytes(answer.substring(2))
            if (can && data.isNotEmpty()) data = data.drop(1).take(data[0] * 2)
            for (pair in data.chunked(2)) {
                if (pair.size == 2 && (pair[0] != 0 || pair[1] != 0)) codes.add(name(pair[0], pair[1]))
            }
        }
        return codes.toList()
    }

    private fun name(high: Int, low: Int) =
        "PCBU"[high shr 6].toString() + ((high shr 4) and 3) + "%X%02X".format(java.util.Locale.US, high and 15, low)
}
