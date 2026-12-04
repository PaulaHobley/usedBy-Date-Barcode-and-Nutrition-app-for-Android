package au.com.usedbydate
fun main() {
var passed = 0; var failed = 0
fun record(id: String, ok: Boolean, actual: String) { if(ok) passed++ else failed++; println("$id\t${if(ok) "PASS" else "FAIL"}\t$actual") }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY 09/12/26")), 2026); record("T01", f.candidates.any { it.date.toString() == "2026-12-09" && it.kind.name == "USE_BY" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BEST BEFORE 09 DEC 2026")), 2026); record("T02", f.candidates.any { it.date.toString() == "2026-12-09" && it.kind.name == "BEST_BEFORE" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BEST BEFORE 09/DEC/2026 12:45 L32084")), 2026); record("T03", f.candidates.any { it.date.toString() == "2026-12-09" && it.kind.name == "BEST_BEFORE" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BAKED ON 09.12.26")), 2026); record("T04", f.candidates.any { it.date.toString() == "2026-12-09" && it.kind.name == "BAKED_ON" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY 13122025")), 2026); record("T05", f.candidates.any { it.date.toString() == "2025-12-13" && it.kind.name == "USE_BY" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BEST BEFORE 08/01/2026")), 2026); record("T06", f.candidates.any { it.date.toString() == "2026-01-08" && it.kind.name == "BEST_BEFORE" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BB 22 Jan 2028")), 2026); record("T07", f.candidates.any { it.date.toString() == "2028-01-22" && it.kind.name == "BEST_BEFORE" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY 12 09 2025")), 2026); record("T08", f.candidates.any { it.date.toString() == "2025-09-12" && it.kind.name == "USE_BY" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BEST BEFORE 03OCT2025 Batch 231004A001")), 2026); record("T09", f.candidates.any { it.date.toString() == "2025-10-03" && it.kind.name == "BEST_BEFORE" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY 06/06 #41")), 2026); record("T10", f.candidates.isEmpty(), f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BEST BEFORE 12/2027")), 2026); record("T11", f.candidates.isEmpty(), f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY 31/02/26")), 2026); record("T12", f.candidates.isEmpty(), f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("L32084 12:45")), 2026); record("T13", f.candidates.isEmpty(), f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("9310036045359")), 2026); record("T14", f.candidates.isEmpty(), f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("PACKED ON 09/12/26")), 2026); record("T15", f.candidates.any { it.date.toString() == "2026-12-09" && it.kind.name == "PACKED_ON" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY O9/12/26")), 2026); record("T16", f.candidates.any { it.date.toString() == "2026-12-09" && it.kind.name == "USE_BY" } && f.candidates.all { it.corrected }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY 29/02/2024")), 2026); record("T17", f.candidates.any { it.date.toString() == "2024-02-29" && it.kind.name == "USE_BY" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY 29/02/2025")), 2026); record("T18", f.candidates.isEmpty(), f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BAKED FOR 09/12/26")), 2026); record("T19", f.candidates.any { it.date.toString() == "2026-12-09" && it.kind.name == "BAKED_FOR" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BEST BEFORE SEE BASE")), 2026); record("T20", f.candidates.isEmpty(), f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY 5122025")), 2026); record("T21", f.candidates.isEmpty(), f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY 12/09/26")), 2026); record("T22", f.candidates.any { it.date.toString() == "2026-09-12" && it.kind.name == "USE_BY" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("LOT 09/12/26")), 2026); record("T23", f.candidates.isEmpty(), f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BEST BEFORE 09/12/2023")), 2026); record("T24", f.candidates.any { it.date.toString() == "2023-12-09" && it.kind.name == "BEST_BEFORE" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("BEST BEFORE: 20.12.25")), 2026); record("T25", f.candidates.any { it.date.toString() == "2025-12-20" && it.kind.name == "BEST_BEFORE" }, f.candidates.toString()) }
run { val f = DateTextParser.read(listOf(DateOcrLine("USE BY 4 JUN")), 2026); record("T26", f.candidates.isEmpty(), f.candidates.toString()) }
run { val t=DateScanTracker(); val f=DateTextParser.read(listOf(DateOcrLine("USE BY 09/12/26")),2026); record("RPT1",t.observe(f,1000)==null && t.observe(f,1200)!=null,t.status) }
run { val t=DateScanTracker(); val f=DateTextParser.read(listOf(DateOcrLine("USE BY O9/12/26")),2026); val a=t.observe(f,1000); val b=t.observe(f,1300); val c=t.observe(f,1600); val d=t.observe(f,1900); record("COR1",a==null && b==null && c==null && d?.corrected==true,t.status) }
run { val t=DateScanTracker(); val f=DateTextParser.read(listOf(DateOcrLine("USE BY 09/12/26"),DateOcrLine("BEST BEFORE 09/12/26")),2026); t.observe(f,1000); record("CON1",t.observe(f,1200)==null,t.status) }
run { val f=DateTextParser.read(listOf(DateOcrLine("USE BY",10,10,150,30),DateOcrLine("09/12/26",10,32,150,52)),2026); record("GEO1",f.candidates.any { it.kind==DateKind.USE_BY },f.candidates.toString()) }
run { val f=DateTextParser.read(listOf(DateOcrLine("USE BY",10,10,150,30),DateOcrLine("09/12/26",500,300,650,320)),2026); record("GEO2",f.candidates.none { it.kind==DateKind.USE_BY },f.candidates.toString()) }
run { val f=DateCameraFrame(listOf(DateOcrLine("USE BY",400,400,500,420)),1000,1000); val z=AutoDateZoom().next(f,1f,1f,8f,1000); record("ZOOM1",z!=null && z>1f && z<=3f,z.toString()) }
run { val f=DateCameraFrame(listOf(DateOcrLine("USE BY 09/12/26",400,400,600,420)),1000,1000); val z=AutoDateZoom().next(f,1f,1f,8f,1000); record("ZOOM2",z==null,z.toString()) }
run { val f=DateCameraFrame(emptyList(),1000,1000); val z=AutoDateZoom().next(f,2f,1f,8f,1000); record("ZOOM3",z!=null && z<2f && z>=1f,z.toString()) }
run { val f=DateCameraFrame(listOf(DateOcrLine("USE BY",400,400,500,420)),1000,1000,focus=DateFocus.FAILED); val z=AutoDateZoom().next(f,2f,1f,8f,1000); record("ZOOM4",z!=null && z<2f,z.toString()) }
println("TOTAL passed=$passed failed=$failed"); if(failed>0) kotlin.system.exitProcess(1)
}
