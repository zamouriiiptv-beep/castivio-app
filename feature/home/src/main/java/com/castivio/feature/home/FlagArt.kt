package com.castivio.feature.home

/**
 * The drawable for a flag key from `headingFlag`: a square picture, clipped round where it is drawn.
 *
 * Shipped in the app rather than drawn from the system's emoji (owner, 2026-12-01): an older television's font has
 * no flags and would print `FR`. Rendered from the flag-icons set (MIT, `third_party/flag-icons/LICENSE`) at 96
 * pixels, about 1 KB each. A `when` and not a lookup by name, so a flag that is named in `FLAG_NAMES` and missing
 * here fails to compile rather than drawing nothing.
 */
internal fun flagDrawable(key: String): Int? = when (key) {
    "fr" -> R.drawable.flag_fr
    "gb" -> R.drawable.flag_gb
    "us" -> R.drawable.flag_us
    "ca" -> R.drawable.flag_ca
    "de" -> R.drawable.flag_de
    "it" -> R.drawable.flag_it
    "es" -> R.drawable.flag_es
    "pt" -> R.drawable.flag_pt
    "br" -> R.drawable.flag_br
    "nl" -> R.drawable.flag_nl
    "be" -> R.drawable.flag_be
    "ch" -> R.drawable.flag_ch
    "at" -> R.drawable.flag_at
    "pl" -> R.drawable.flag_pl
    "tr" -> R.drawable.flag_tr
    "gr" -> R.drawable.flag_gr
    "ro" -> R.drawable.flag_ro
    "bg" -> R.drawable.flag_bg
    "rs" -> R.drawable.flag_rs
    "hr" -> R.drawable.flag_hr
    "al" -> R.drawable.flag_al
    "se" -> R.drawable.flag_se
    "no" -> R.drawable.flag_no
    "dk" -> R.drawable.flag_dk
    "fi" -> R.drawable.flag_fi
    "ru" -> R.drawable.flag_ru
    "ua" -> R.drawable.flag_ua
    "ie" -> R.drawable.flag_ie
    "ma" -> R.drawable.flag_ma
    "dz" -> R.drawable.flag_dz
    "tn" -> R.drawable.flag_tn
    "eg" -> R.drawable.flag_eg
    "sa" -> R.drawable.flag_sa
    "ae" -> R.drawable.flag_ae
    "qa" -> R.drawable.flag_qa
    "kw" -> R.drawable.flag_kw
    "lb" -> R.drawable.flag_lb
    "jo" -> R.drawable.flag_jo
    "iq" -> R.drawable.flag_iq
    "sy" -> R.drawable.flag_sy
    "ps" -> R.drawable.flag_ps
    "ly" -> R.drawable.flag_ly
    "sd" -> R.drawable.flag_sd
    "om" -> R.drawable.flag_om
    "bh" -> R.drawable.flag_bh
    "ye" -> R.drawable.flag_ye
    "ir" -> R.drawable.flag_ir
    "af" -> R.drawable.flag_af
    "pk" -> R.drawable.flag_pk
    "in" -> R.drawable.flag_in
    "bd" -> R.drawable.flag_bd
    "cn" -> R.drawable.flag_cn
    "jp" -> R.drawable.flag_jp
    "kr" -> R.drawable.flag_kr
    "ph" -> R.drawable.flag_ph
    "id" -> R.drawable.flag_id
    "my" -> R.drawable.flag_my
    "th" -> R.drawable.flag_th
    "vn" -> R.drawable.flag_vn
    "mx" -> R.drawable.flag_mx
    "ar" -> R.drawable.flag_ar
    "co" -> R.drawable.flag_co
    "cl" -> R.drawable.flag_cl
    "au" -> R.drawable.flag_au
    "nz" -> R.drawable.flag_nz
    "za" -> R.drawable.flag_za
    "ng" -> R.drawable.flag_ng
    "sn" -> R.drawable.flag_sn
    "arab" -> R.drawable.flag_arab
    "cz" -> R.drawable.flag_cz
    "sk" -> R.drawable.flag_sk
    "hu" -> R.drawable.flag_hu
    "si" -> R.drawable.flag_si
    "ba" -> R.drawable.flag_ba
    "mk" -> R.drawable.flag_mk
    "am" -> R.drawable.flag_am
    "az" -> R.drawable.flag_az
    "ge" -> R.drawable.flag_ge
    else -> null
}
