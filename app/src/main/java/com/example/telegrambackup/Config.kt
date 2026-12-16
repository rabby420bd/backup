package com.example.telegrambackup

import android.content.Context

/**
 * অ্যাপ বিল্ড করার সময় এখানে বট টোকেন বসাতে হবে।
 * এটা ইউজার ইন্টারফেস থেকে নেওয়া হয় না — শুধু Telegram ID (chat_id)
 * ইউজার প্রথমবার অ্যাপ ওপেন করলে দেবে (SetupActivity এ)।
 *
 * নিরাপত্তার জন্য ভবিষ্যতে এটাকে local.properties / BuildConfig এ সরানো যেতে পারে,
 * যাতে সোর্স কোডে সরাসরি টোকেন না থাকে এবং ভুলে GitHub এ পুশ না হয়।
 */
object Config {
    const val BOT_TOKEN: String = "9234609939:AAEujlVfN7MQM6KykgEvCEada2jx51NXGAw"

    /**
     * আসল টোকেন এখান থেকে নিন — কোথাও সরাসরি BOT_TOKEN ব্যবহার করবেন না।
     * PIN-সুরক্ষিত সেটিংস স্ক্রিন থেকে টোকেন বদলানো হলে সেটা SharedPreferences এ
     * সেভ থাকে এবং এখানে অগ্রাধিকার পায়; না বদলালে উপরের বিল্ড-টাইম টোকেনই ব্যবহৃত হয়।
     */
    fun getBotToken(context: Context): String {
        val prefs = context.getSharedPreferences("backup_config", Context.MODE_PRIVATE)
        val override = prefs.getString("runtime_bot_token", null)
        return if (!override.isNullOrBlank()) override else BOT_TOKEN
    }

    /**
     * এই নামের ফোল্ডারের ছবি/ভিডিও ব্যাকআপ হবে না।
     * ফোল্ডারের নাম কেস-ইনসেনসিটিভভাবে মেলানো হয় (যেমন "whatsapp images" ও মিলবে)।
     * প্রয়োজনমতো এখানে নতুন ফোল্ডারের নাম যোগ/বাদ দিন।
     */
    /**
     * টোকেন-পরিবর্তন স্ক্রিন আনলক করার জন্য প্রি-সেট PIN — যেকোনো একটা দিলেই হবে।
     */
    val PRESET_PINS: List<String> = listOf("2001", "123123", "03157", "603157")

    val EXCLUDED_FOLDERS: List<String> = listOf(
        "WhatsApp Images",
        "Messenger",
        "Telegram Images"
    )
}
