package vn.natfuticket.gate.feature.events

// Only the four request fields go to the API. The event and role are not editable.
internal class StaffRegistration(name: String, address: String, number: String, private val password: String) {
    val fullName = name.trim()
    val email = address.trim().lowercase()
    val phone = number.replace(Regex("""[\s().-]"""), "").let {
        if (it.startsWith("+84")) "0" + it.drop(3) else it
    }

    fun error(confirmation: String): String? = when {
        fullName.length !in 2..150 -> "Họ tên cần từ 2 đến 150 ký tự."
        email.length > 254 || !Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""").matches(email) ->
            "Email không đúng định dạng."
        !Regex("0[35789][0-9]{8}").matches(phone) -> "Số điện thoại phải gồm 10 chữ số Việt Nam hợp lệ."
        !Regex("""(?=.*[a-z])(?=.*[A-Z])(?=.*[0-9])\S{8,72}""").matches(password) ->
            "Mật khẩu cần 8–72 ký tự, có chữ hoa, chữ thường và số, không có khoảng trắng."
        password.toByteArray().size > 72 -> "Mật khẩu không được vượt quá 72 byte UTF-8."
        password != confirmation -> "Xác nhận mật khẩu chưa khớp."
        else -> null
    }
}
