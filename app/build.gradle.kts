import java.util.Properties

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
val hasReleaseKeystore = keystoreProps.getProperty("storeFile")?.let { rootProject.file(it).exists() } == true

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.zhaoxi.app"
    compileSdk = 36
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.zhaoxi.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 323
        versionName = "2.29.2"
        vectorDrawables { useSupportLibrary = true }
    }

    signingConfigs {
        create("release") {
            if (hasReleaseKeystore) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                // 开启 v2 + v3 签名方案（minSdk 26 平台标准签名方案，证书指纹与历史官方包完全一致）
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = if (hasReleaseKeystore) signingConfigs.getByName("release") else null
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += listOf(
                "META-INF/NOTICE.md", "META-INF/LICENSE.md", "META-INF/LICENSE.txt", "META-INF/NOTICE.txt",
                "META-INF/*.SF", "META-INF/*.RSA", "META-INF/*.DSA"
            )
            merges += listOf("META-INF/mailcap", "META-INF/mailcap.default")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    // 离线 OCR 的 ML Kit 原生库约 11 MB/ABI：按 ABI 拆包，发布 arm64-v8a（现代手机），避免把 4 套 .so 全打进一个包
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
    // 离线 OCR：ML Kit 中文 + 拉丁/数字模型（bundled，APK 内置，无需联网与 Play Services 下载）
    implementation("com.google.mlkit:text-recognition-chinese:16.0.1")
    // 邮件正文 IMAP 只读拉取（用户配置邮箱授权码后本机直连邮件服务器，标题空泛时补全信件正文细节）
    implementation("com.sun.mail:android-mail:1.6.7")
    implementation("com.sun.mail:android-activation:1.6.7")
    // PDF 原文件直接文本层提取（优先精确文字坐标，扫描版 PDF 自动回退系统渲染 OCR）；排除未用到的 BouncyCastle 减小体积
    implementation("com.tom-roush:pdfbox-android:2.0.27.0") {
        exclude(group = "org.bouncycastle")
    }
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}


// 仅在真正执行 packageRelease 任务时强制校验正式密钥库（放在 doFirst 而非 buildTypes 配置块，避免 CI 跑 assembleDebug 评估配置时报错）
tasks.matching { it.name == "packageRelease" }.configureEach {
    doFirst {
        if (!hasReleaseKeystore) throw GradleException("缺少正式签名密钥库，禁止用 debug 签名或未签名包构建 Release APK")
    }
}
