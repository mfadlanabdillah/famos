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
        ImportApp("Jenius (SMBC)", listOf("com.btpn.dc"), WalletType.BANK),
        ImportApp("BCA mobile", listOf("com.bca"), WalletType.BANK),
        ImportApp("myBCA", listOf("com.bca.mybca.omni.android"), WalletType.BANK),
        ImportApp("Bank Jago", listOf("com.jago.digitalBanking"), WalletType.BANK),
        ImportApp("SeaBank", listOf("id.co.bankbkemobile.digitalbank"), WalletType.BANK),
        ImportApp("OCTO by CIMB Niaga", listOf("id.co.cimbniaga.mobile.android"), WalletType.BANK),
        ImportApp("UOB TMRW", listOf("com.uob.id.digitalbank"), WalletType.BANK),
        ImportApp("BNI Mobile Banking", listOf("src.com.bni"), WalletType.BANK),
        ImportApp("Flip", listOf("id.flip"), WalletType.EWALLET),
        ImportApp("LinkAja", listOf("com.telkom.mwallet"), WalletType.EWALLET),
    )

    fun forPackage(packageName: String): ImportApp? = all.firstOrNull { packageName in it.packages }
}
