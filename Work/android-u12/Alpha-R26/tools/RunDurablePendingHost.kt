package de.dartvision.neo.recovery

import de.dartvision.neo.GameCodec
import de.dartvision.neo.domain.*
import java.nio.file.*
import java.util.Base64
import java.util.concurrent.TimeUnit

/** The same versioned JSON payload used by the Android journal. */
private fun fixturePayload(): String {
    val game = DartsGame(GameSettings(GameMode.X301, listOf("Spieler Ä", "Spieler Ö"), outRule = OutRule.STRAIGHT))
    game.throwDart(Hit.triple(20))
    game.throwDart(Hit.single(20))
    game.throwDart(Hit.MISS)
    game.nextPlayer()
    return GameCodec.encode(game)
}
private fun transport(python:String,script:String,db:String,action:String,r:PendingRequest):Receipt {
    val process=ProcessBuilder(python,script,action,db).redirectError(ProcessBuilder.Redirect.INHERIT).start()
    try {
        process.outputStream.use{it.write(PendingCodec.encode(r))}
        val reader=java.util.concurrent.FutureTask { process.inputStream.bufferedReader(Charsets.UTF_8).use{it.readText()} }
        Thread(reader,"receipt-reader").apply{isDaemon=true;start()}
        if(!process.waitFor(8,TimeUnit.SECONDS) || process.exitValue()!=0)return Receipt(ReceiptStatus.UNKNOWN)
        val lines=reader.get(2,TimeUnit.SECONDS).trimEnd().split('\n')
        val status=ReceiptStatus.valueOf(lines[0])
        return if(status==ReceiptStatus.COMMITTED){require(lines.size==3);Receipt(status,PendingCodec.decode(Base64.getDecoder().decode(lines[2])),lines[1].toLong())}
        else{require(lines.size==1);Receipt(status)}
    } finally {if(process.isAlive)process.destroyForcibly()}
}
fun main(args:Array<String>) {
    require(args.size in 5..8)
    val action=args[0];val root=Paths.get(args[1]);val python=args[2];val script=args[3];val db=args[4]
    val store = DurablePendingHost(root) { point ->
        if (action == "write-enospc" && point == PendingWritePoint.BEFORE_WRITE) {
            throw FileSystemException(root.toString(), null, "Injected ENOSPC at pending write")
        }
        if (action == "halt-before-rename" && point == PendingWritePoint.TEMP_FORCED) Runtime.getRuntime().halt(85)
        if (action == "halt-before-directory-sync" && point == PendingWritePoint.RENAMED) Runtime.getRuntime().halt(86)
    }
    val result=when(action){
        "query", "restore" -> store.reconcile { transport(python, script, db, "query", it) }
        else->{
            require(args.size==8)
            val r=PendingRequest(args[5],"session",args[6].toLong(),fixturePayload(),args[7])
            store.submit(r){
                when(action){
                    "crash-after-pending"->Runtime.getRuntime().halt(83)
                    "pause-after-pending"->{Files.writeString(root.resolve("ready"),"ready",StandardOpenOption.CREATE_NEW);Thread.sleep(60000)}
                }
                transport(python, script, db, if (action == "crash-after-ack") "submit" else action, it)
            }
        }
    }
    if (action == "crash-after-ack" && result.status == ReceiptStatus.COMMITTED) Runtime.getRuntime().halt(84)
    val restored = if (action == "restore" && result.status == ReceiptStatus.COMMITTED) {
        try {
            GameCodec.decode(checkNotNull(result.request).payload)
        } catch (_: Exception) {
            println(ReceiptStatus.CONFLICT.name)
            return
        }
    } else null
    println(result.status.name)
    if (result.status == ReceiptStatus.COMMITTED) {
        println(result.revision)
        println(Base64.getEncoder().encodeToString(PendingCodec.encode(checkNotNull(result.request))))
    }
    if (restored != null) {
        println(GameCodec.encode(restored))
        while (restored.undo()) println(GameCodec.encode(restored))
    }
}
