package id.famos.app.core.domain

/** A payment app whose notifications can be imported. [packages] lists the known Android package names. */
data class ImportApp(val label: String, val packages: List<String>, val walletType: WalletType)

object ImportApps {
    val all: List<ImportApp> = listOf(
        ImportApp("BRImo", listOf("id.co.bri.brimo"), WalletType.BANK),
        ImportApp("GoPay (Gojek)", listOf("com.gojek.app"), WalletType.EWALLET),
        ImportApp("Livin' by Mandiri", listOf("id.bmri.livin"), WalletType.BANK),
        ImportApp("DANA", listOf("id.dana"), WalletType.EWALLET),
        ImportApp("OVO", listOf("ovo.id"), WalletType.EWALLET),
        ImportApp("ShopeePay (Shopee)", listOf("com.shopee.id"), WalletType.EWALLET),
        ImportApp("Jenius", listOf("com.btpn.dc"), WalletType.BANK),
    )

    fun forPackage(packageName: String): ImportApp? = all.firstOrNull { packageName in it.packages }
}
