import com.example.util.TechnicalIndicatorData

/** 1.2 에서 더한 지표(예전 판에는 없으므로 old 쪽은 빈 목록) */
fun extraColumns(ind: TechnicalIndicatorData): List<Pair<String, List<Double?>>> = listOf(
    "cci20" to ind.cci20,
    "supertrend" to ind.supertrend.map { it?.value },
    "supertrend_dir" to ind.supertrend.map { p -> p?.let { if (it.up) 1.0 else -1.0 } },
    "plus_di" to ind.adx14.map { it?.plusDi },
    "minus_di" to ind.adx14.map { it?.minusDi },
    "adx14" to ind.adx14.map { it?.adx }
)
