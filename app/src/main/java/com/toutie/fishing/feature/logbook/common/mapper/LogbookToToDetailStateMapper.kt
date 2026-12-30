package com.toutie.fishing.feature.logbook.common.mapper

import com.toutie.fishing.core.firebase.firestore.domain.model.Logbook
import com.toutie.fishing.feature.logbook.common.state.ToDetailState

internal fun Logbook.toToDetailState(isInEditMode: Boolean): ToDetailState {
    return ToDetailState(
        isInEditMode = isInEditMode,
        id = id,
        email = email,
        jenisIkan = jenisIkan,
        jumlahIkan = jumlahIkan,
        waktuPenangkapan = waktuPenangkapan,
        tempatPenangkapan = tempatPenangkapan,
        fotoIkan = fotoIkan,
        beratIkan = beratIkan,
        panjangIkan = panjangIkan,
        umpan = umpan,
        dilepaskan = dilepaskan,
        catatan = catatan,
    )
}
