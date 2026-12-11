package com.gituploader

import android.app.Application

class GitUploaderApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
    }
}
