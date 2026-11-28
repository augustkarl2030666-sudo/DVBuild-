plugins { id("org.jetbrains.kotlin.jvm") }
kotlin { jvmToolchain(17) }
dependencies { testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.2.21"); testImplementation("junit:junit:4.13.2") }
tasks.test { useJUnit() }
