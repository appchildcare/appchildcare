package com.yas.cunaco.model

import androidx.annotation.StringRes
import com.yas.cunaco.R

enum class CounterType(@StringRes val titleRes: Int) {
    SLEEP(R.string.counter_notification_title_sleep),
    BREASTFEEDING(R.string.counter_notification_title_breastfeeding)
}