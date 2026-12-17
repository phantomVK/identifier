Identifier
=========

[![](https://jitpack.io/v/phantomVK/Identifier.svg)](https://jitpack.io/#phantomVK/Identifier) [![license](https://img.shields.io/badge/License-Apache2.0-brightgreen)](https://github.com/phantomVK/SlideBack/blob/master/LICENSE)

[中文README](./README_CN.md)

Summary
-----------

The Open Anonymous Device Identifier for Android. More infomation see [Compatibility list](./COMPATIBILITY_LIST.md)

```text
# Information
- Ver: v0.8.26_9b7e227_debug
- Manufacturer: OnePlus, Brand: OnePlus
- Model: KB2000, Device: OnePlus8T
- Release: Android 14 (SDK_INT: 34)
- Display: KB2000_14.0.0.602(CN01)
- Incremental: R.1983865_1_2

# Result:
 * oaid: 85308E3D0E7C460000B39738D507BD4Ab2a66a8bfc942a3fdf61c856e1f38ac0
 * aaid: E72DD59E5382420000497925A6624CC910d2461ae6f547cd490cee4be85b52cb
 * vaid: null
 * gaid: abbb733d-0000-4680-9664-a458d4a2437d
```

Download
-----------
Download the dependency from __JitPack__ using __Gradle__.

```groovy
// build.gradle(Project)
allprojects {
    repositories {
        maven { url 'https://jitpack.io' }
    }
}

// build.gradle(:app)
dependencies {
    implementation "com.github.phantomVK:Identifier:latest.release@aar"
}
```

Usage
-------

Call `initIdentifier()` from your app's `Application.onCreate()`. Pass a function that reads your app's current privacy consent state.

```kotlin
import android.content.Context
import com.phantomvk.identifier.IdentifierManager
import java.util.concurrent.Executors

fun initIdentifier(context: Context, isPrivacyAccepted: () -> Boolean) {
  IdentifierManager.Builder(context)
    .setDebug(false)
    .setExecutor(Executors.newSingleThreadExecutor()) // Optional: supply an ExecutorService
    .setMergeRequests(false) // Optional: merge requests (default: false)
    .setPrivacyAcceptedListener { isPrivacyAccepted() }
    .build()
}
```

To use the library's default executor, omit `setExecutor()`. To supply your own logger, call `setLogger()` on the builder.

How to query the OAID:

```kotlin
import com.phantomvk.identifier.IdentifierManager
import com.phantomvk.identifier.disposable.Disposable
import com.phantomvk.identifier.functions.Consumer
import com.phantomvk.identifier.model.IdConfig
import com.phantomvk.identifier.model.IdentifierResult
import com.phantomvk.identifier.model.MemoryConfig

fun queryIdentifier(): Disposable {
  val consumer = object : Consumer {
    override fun onSuccess(result: IdentifierResult) {}
    override fun onError(msg: String, throwable: Throwable?) {}
  }

  return IdentifierManager.build()
    .enableAsyncCallback(false) // Deliver callbacks on the main thread (default)
    .enableExperimental(false)
    .enableVerifyLimitAdTracking(false)
    .setIdConfig(
      IdConfig(
        isAaidEnabled = false,
        isVaidEnabled = false,
        isGoogleAdsIdEnabled = false // Set to true to also query the Google advertising ID
      )
    )
    .setMemoryConfig(MemoryConfig(false)) // Disable the in-memory result cache (default)
    .subscribe(consumer)
}
```

Example of results

```
 * oaid: c220daa990000000 // If only gaid is available, Oaid is empty
 * aaid: e7deddda-0000-0000-9ffb-a00003c05e56
 * vaid: cb82b86710000000
 * gaid: aa1819fe-0000-0000-b484-c00008457221
```

R8 / Proguard
--------
The specific rules are already bundled into the aar which can be interpreted by R8 automatically

License
--------

```
Copyright 2024 WenKang Tan(phantomVK)

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

   http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```