package id.famos.app.core.db

import androidx.room.TypeConverter
import id.famos.app.core.domain.AssetType
import id.famos.app.core.domain.CategoryKind
import id.famos.app.core.domain.RefType
import id.famos.app.core.domain.TxSource
import id.famos.app.core.domain.TxType
import id.famos.app.core.domain.WalletType
import java.time.Instant
import java.time.LocalDate

class Converters {
    @TypeConverter fun instantToLong(v: Instant?): Long? = v?.toEpochMilli()
    @TypeConverter fun longToInstant(v: Long?): Instant? = v?.let(Instant::ofEpochMilli)
    @TypeConverter fun dateToString(v: LocalDate?): String? = v?.toString()
    @TypeConverter fun stringToDate(v: String?): LocalDate? = v?.let(LocalDate::parse)
    @TypeConverter fun refTypeToString(v: RefType): String = v.name
    @TypeConverter fun stringToRefType(v: String): RefType = RefType.valueOf(v)
    @TypeConverter fun txTypeToString(v: TxType): String = v.name
    @TypeConverter fun stringToTxType(v: String): TxType = TxType.valueOf(v)
    @TypeConverter fun txSourceToString(v: TxSource): String = v.name
    @TypeConverter fun stringToTxSource(v: String): TxSource = TxSource.valueOf(v)
    @TypeConverter fun walletTypeToString(v: WalletType): String = v.name
    @TypeConverter fun stringToWalletType(v: String): WalletType = WalletType.valueOf(v)
    @TypeConverter fun categoryKindToString(v: CategoryKind): String = v.name
    @TypeConverter fun stringToCategoryKind(v: String): CategoryKind = CategoryKind.valueOf(v)
    @TypeConverter fun assetTypeToString(v: AssetType): String = v.name
    @TypeConverter fun stringToAssetType(v: String): AssetType = AssetType.valueOf(v)
}
