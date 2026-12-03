plugins {
    base
}

group = "org.openra2"
version = "0.1.0"

tasks.wrapper {
    gradleVersion = "8.14.3"
    distributionType = Wrapper.DistributionType.BIN
    networkTimeout = 60_000
    validateDistributionUrl = true
}
