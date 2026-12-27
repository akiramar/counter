package me.tsukanov.counter

import android.app.Activity
import android.app.Application
import com.google.android.material.color.DynamicColors
import dagger.android.DispatchingAndroidInjector
import me.tsukanov.counter.domain.CounterApplicationComponent
import me.tsukanov.counter.domain.CounterModule
import me.tsukanov.counter.domain.DaggerCounterApplicationComponent
import me.tsukanov.counter.infrastructure.AutoBackupJob
import javax.inject.Inject

class CounterApplication : Application() {
    companion object {
        var appPackageName: String? = null

        var component: CounterApplicationComponent? = null
            private set
    }

    @JvmField
    @Inject
    var dispatchingAndroidInjector: DispatchingAndroidInjector<Activity>? = null

    override fun onCreate() {
        super.onCreate()

        component = DaggerCounterApplicationComponent.builder()
            .counterModule(CounterModule(this))
            .build()

        appPackageName = applicationContext.packageName

        AutoBackupJob.schedule(this)

        DynamicColors.applyToActivitiesIfAvailable(this)
    }
}
