package android.security.keystore

import java.security.spec.AlgorithmParameterSpec

object KeyProperties {
  const val KEY_ALGORITHM_EC = "EC"
  const val PURPOSE_SIGN = 4
  const val DIGEST_SHA256 = "SHA-256"
}

class KeyGenParameterSpec private constructor(internal val alias: String) : AlgorithmParameterSpec {
  class Builder(private val alias: String, purposes: Int) {
    fun setAlgorithmParameterSpec(spec: AlgorithmParameterSpec) = this
    fun setDigests(vararg digests: String) = this
    fun build() = KeyGenParameterSpec(alias)
  }
}
