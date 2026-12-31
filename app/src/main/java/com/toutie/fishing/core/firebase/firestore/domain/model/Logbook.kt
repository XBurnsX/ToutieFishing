package com.toutie.fishing.core.firebase.firestore.domain.model

import android.os.Parcelable
import androidx.annotation.Keep
import com.toutie.fishing.core.compat.Timestamp
import com.toutie.fishing.core.compat.DocumentId
import com.toutie.fishing.core.compat.PropertyName
import kotlinx.parcelize.Parcelize

@Keep
@Parcelize
data class Logbook(
    @DocumentId val id: String? = null,
    val email: String? = null,
    @get:PropertyName("jenis_ikan") @set:PropertyName("jenis_ikan") var jenisIkan: String? = null,
    @get:PropertyName("jumlah_ikan") @set:PropertyName("jumlah_ikan") var jumlahIkan: Int? = null,
    @get:PropertyName("waktu_penangkapan")
    @set:PropertyName("waktu_penangkapan")
    var waktuPenangkapan: Timestamp? = Timestamp.now(),
    @get:PropertyName("tempat_penangkapan")
    @set:PropertyName("tempat_penangkapan")
    var tempatPenangkapan: String? = null,
    @get:PropertyName("foto_ikan") @set:PropertyName("foto_ikan") var fotoIkan: String? = null,
    @get:PropertyName("berat_ikan") @set:PropertyName("berat_ikan") var beratIkan: Double? = null,
    @get:PropertyName("panjang_ikan")
    @set:PropertyName("panjang_ikan")
    var panjangIkan: Double? = null,
    @get:PropertyName("umpan") @set:PropertyName("umpan") var umpan: String? = null,
    @get:PropertyName("dilepaskan") @set:PropertyName("dilepaskan") var dilepaskan: Boolean? = null,
    val catatan: String? = null,
    val sky: String? = null,
    val tempC: Double? = null,
    val windKmh: Double? = null,
    val pressureHpa: Double? = null,
) : Parcelable
