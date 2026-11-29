package com.paravario.parawatch

import android.app.Application

class ParaApp : Application() {
    val model by lazy { FlightModel(this) }
}
