package com.example.telegrambackup

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry

/**
 * CameraX কে LifecycleOwner লাগবে, কিন্তু এখানে কোনো Activity/Fragment নেই
 * (সম্পূর্ণ UI ছাড়া ব্যাকগ্রাউন্ডে ছবি তোলা হচ্ছে)। তাই এই ছোট ক্লাসটা
 * ম্যানুয়ালি lifecycle state পরিবর্তন করার জন্য।
 */
class ServiceLifecycleOwner : LifecycleOwner {
    private val registry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = registry

    fun start() {
        registry.currentState = Lifecycle.State.CREATED
        registry.currentState = Lifecycle.State.STARTED
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
