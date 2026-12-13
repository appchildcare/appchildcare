package com.cu.cunaco.model

data class UserRegistrationData(
    var email: String = "",
    var password: String = "",
    var repeatPassword: String = "",
    var displayName: String = ""
)
