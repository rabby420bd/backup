package com.example.telegrambackup

import android.content.Context
import android.provider.ContactsContract
import java.io.File

object ContactsBackup {

    /**
     * ফোনের সব কন্টাক্ট একটা স্ট্যান্ডার্ড VCF ফাইলে রূপান্তর করে Telegram এ পাঠায়।
     * ফোন হারিয়ে গেলেও এই ফাইলটা যেকোনো ফোনের Contacts অ্যাপে ইমপোর্ট করা যাবে।
     */
    suspend fun backupContacts(context: Context, uploader: TelegramUploader) {
        val vcfContent = try {
            buildVcf(context)
        } catch (e: SecurityException) {
            android.util.Log.e("ContactsBackup", "READ_CONTACTS পারমিশন নেই: ${e.message}")
            return
        } catch (e: Exception) {
            android.util.Log.e("ContactsBackup", "কন্টাক্ট পড়তে ব্যর্থ: ${e.message}")
            return
        }
        if (vcfContent.isBlank()) return

        val file = File(context.cacheDir, "contacts_backup.vcf")
        file.writeText(vcfContent)

        uploader.uploadMedia(
            file = file,
            isVideo = false,
            deviceModel = "📇 কন্টাক্ট ব্যাকআপ",
            capturedAtEpochMillis = System.currentTimeMillis()
        )
        file.delete()
    }

    private fun buildVcf(context: Context): String {
        val builder = StringBuilder()
        val resolver = context.contentResolver

        val cursor = resolver.query(
            ContactsContract.Contacts.CONTENT_URI,
            arrayOf(ContactsContract.Contacts._ID, ContactsContract.Contacts.DISPLAY_NAME),
            null, null, null
        ) ?: return ""

        cursor.use {
            val idIndex = it.getColumnIndex(ContactsContract.Contacts._ID)
            val nameIndex = it.getColumnIndex(ContactsContract.Contacts.DISPLAY_NAME)

            while (it.moveToNext()) {
                val contactId = it.getString(idIndex)
                val name = it.getString(nameIndex) ?: "Unknown"

                val phones = mutableListOf<String>()
                val phoneCursor = resolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                    "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?",
                    arrayOf(contactId),
                    null
                )
                phoneCursor?.use { pc ->
                    val numberIndex = pc.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (pc.moveToNext()) {
                        phones.add(pc.getString(numberIndex))
                    }
                }

                if (phones.isEmpty()) continue // নম্বর ছাড়া কন্টাক্ট বাদ

                builder.append("BEGIN:VCARD\n")
                builder.append("VERSION:3.0\n")
                builder.append("FN:$name\n")
                phones.forEach { number ->
                    builder.append("TEL;TYPE=CELL:$number\n")
                }
                builder.append("END:VCARD\n")
            }
        }
        return builder.toString()
    }
}
