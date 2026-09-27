package id.famos.app.core.db

import androidx.room.TypeConverter
import id.famos.app.core.domain.AssetType
import id.famos.app.core.domain.RefType
import java.time.Instant
import java.time.LocalDate

class Converters {
    @TypeConverter fun instantToLong(v: Instant?): Long? = v?.toEpochMilli()
    @TypeConverter fun longToInstant(v: Long?): Instant? = v?.let(Instant::ofEpochMilli)
    @TypeConverter fun dateToString(v: LocalDate?): String? = v?.toString()
    @TypeConverter fun stringToDate(v: String?): LocalDate? = v?.let(LocalDate::parse)
    @TypeConverter fun refTypeToString(v: RefType): String = v.name
    @TypeConverter fun stringToRefType(v: String): RefType = RefType.valueOf(v)
    @TypeConverter fun assetTypeToString(v: AssetType): String = v.name
    @TypeConverter fun stringToAssetType(v: String): AssetType = AssetType.valueOf(v)
}
