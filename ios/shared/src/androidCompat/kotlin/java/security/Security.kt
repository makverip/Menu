@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package java.security

import java.io.toByteArray
import java.io.toNSData
import java.security.spec.AlgorithmParameterSpec
import java.security.spec.X509EncodedKeySpec
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.refTo
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryRef
import platform.CoreFoundation.CFErrorRefVar
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringRef
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSNumber
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.SecKeyCopyExternalRepresentation
import platform.Security.SecKeyCopyPublicKey
import platform.Security.SecKeyCreateRandomKey
import platform.Security.SecKeyCreateSignature
import platform.Security.SecKeyCreateWithData
import platform.Security.SecKeyRef
import platform.Security.SecKeyVerifySignature
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrApplicationTag
import platform.Security.kSecAttrIsPermanent
import platform.Security.kSecAttrKeyClass
import platform.Security.kSecAttrKeyClassPublic
import platform.Security.kSecAttrKeySizeInBits
import platform.Security.kSecAttrKeyType
import platform.Security.kSecAttrKeyTypeECSECPrimeRandom
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecClassKey
import platform.Security.kSecKeyAlgorithmECDSASignatureMessageX962SHA256
import platform.Security.kSecPrivateKeyAttrs
import platform.Security.kSecReturnData
import platform.Security.kSecReturnRef
import platform.Security.kSecValueData

open class GeneralSecurityException(message: String?) : Exception(message)
class InvalidKeyException(message: String?) : GeneralSecurityException(message)

/** SHA-256, the only digest the app uses. */
class MessageDigest private constructor() {
  private val data = java.io.ByteArrayOutputStream()

  fun update(bytes: ByteArray) = data.write(bytes)
  fun digest(bytes: ByteArray): ByteArray {
    update(bytes)
    return digest()
  }

  fun digest(): ByteArray {
    val input = data.toByteArray()
    val out = UByteArray(CC_SHA256_DIGEST_LENGTH)
    out.usePinned { o ->
      if (input.isEmpty()) CC_SHA256(null, 0u, o.addressOf(0)) else CC_SHA256(input.refTo(0), input.size.convert(), o.addressOf(0))
    }
    return out.toByteArray()
  }

  companion object {
    fun getInstance(algorithm: String): MessageDigest {
      require(algorithm == "SHA-256") { algorithm }
      return MessageDigest()
    }
  }
}

/**
 * An elliptic-curve P-256 key. Outside iOS it travels as X.509 (SPKI): the same bytes Android and the
 * server use. Apple's functions take only the point itself, so the fixed header is added and removed here.
 */
class PublicKey internal constructor(internal val ref: SecKeyRef) {
  val encoded: ByteArray
    get() {
      val point = CFBridgingRelease(SecKeyCopyExternalRepresentation(ref, null)) as NSData
      return SPKI_P256 + point.toByteArray()
    }

  internal companion object {
    val SPKI_P256 = byteArrayOf(
      0x30, 0x59, 0x30, 0x13, 0x06, 0x07, 0x2A, 0x86.toByte(), 0x48, 0xCE.toByte(), 0x3D, 0x02, 0x01, 0x06,
      0x08, 0x2A, 0x86.toByte(), 0x48, 0xCE.toByte(), 0x3D, 0x03, 0x01, 0x07, 0x03, 0x42, 0x00
    )

    fun decode(spki: ByteArray): PublicKey {
      if (spki.size != SPKI_P256.size + 65 || !spki.copyOf(SPKI_P256.size).contentEquals(SPKI_P256)) {
        throw InvalidKeyException("Not a P-256 public key")
      }
      return dictionary(
        kSecAttrKeyType to kSecAttrKeyTypeECSECPrimeRandom,
        kSecAttrKeyClass to kSecAttrKeyClassPublic
      ) { attributes ->
        withData(spki.copyOfRange(SPKI_P256.size, spki.size)) { point ->
          PublicKey(SecKeyCreateWithData(point, attributes, null) ?: throw InvalidKeyException("Not a point of P-256"))
        }
      }
    }
  }
}

class PrivateKey internal constructor(internal val ref: SecKeyRef)

class Certificate internal constructor(val publicKey: PublicKey)

class KeyFactory private constructor() {
  fun generatePublic(spec: X509EncodedKeySpec): PublicKey = PublicKey.decode(spec.encoded)

  companion object {
    fun getInstance(algorithm: String) = KeyFactory()
  }
}

/** ECDSA over SHA-256, signatures in DER, as `SHA256withECDSA` on the JVM. */
class Signature private constructor() {
  private var signWith: PrivateKey? = null
  private var checkWith: PublicKey? = null
  private val data = java.io.ByteArrayOutputStream()

  fun initSign(key: PrivateKey) { signWith = key }
  fun initVerify(key: PublicKey) { checkWith = key }
  fun update(bytes: ByteArray) = data.write(bytes)

  fun sign(): ByteArray = memScoped {
    val error = alloc<CFErrorRefVar>()
    withData(data.toByteArray()) { message ->
      val signature = SecKeyCreateSignature(signWith!!.ref, kSecKeyAlgorithmECDSASignatureMessageX962SHA256, message, error.ptr)
        ?: throw GeneralSecurityException("Signing failed: ${CFBridgingRelease(error.value)}")
      (CFBridgingRelease(signature) as NSData).toByteArray()
    }
  }

  fun verify(signature: ByteArray): Boolean = withData(data.toByteArray()) { message ->
    withData(signature) { sig ->
      SecKeyVerifySignature(checkWith!!.ref, kSecKeyAlgorithmECDSASignatureMessageX962SHA256, message, sig, null)
    }
  }

  companion object {
    fun getInstance(algorithm: String): Signature {
      require(algorithm == "SHA256withECDSA") { algorithm }
      return Signature()
    }
  }
}

/** The iPhone's keychain, which plays the part of the Android Keystore: the key never leaves this device. */
class KeyStore private constructor() {
  class PrivateKeyEntry internal constructor(val privateKey: PrivateKey) {
    val certificate: Certificate get() = Certificate(PublicKey(SecKeyCopyPublicKey(privateKey.ref)!!))
  }

  fun load(param: Any?) {}
  fun containsAlias(alias: String): Boolean = find(alias) != null
  fun getEntry(alias: String, protection: Any?): Any? = find(alias)?.let { PrivateKeyEntry(PrivateKey(it)) }

  private fun find(alias: String): SecKeyRef? = withData(alias.encodeToByteArray()) { tag ->
    dictionary(
      kSecClass to kSecClassKey,
      kSecAttrApplicationTag to tag,
      kSecAttrKeyType to kSecAttrKeyTypeECSECPrimeRandom,
      kSecReturnRef to kCFBooleanTrue
    ) { query ->
      memScoped {
        val found = alloc<CFTypeRefVar>()
        @Suppress("UNCHECKED_CAST")
        if (SecItemCopyMatching(query, found.ptr) == errSecSuccess) found.value as SecKeyRef? else null
      }
    }
  }

  companion object {
    fun getInstance(type: String) = KeyStore()
  }
}

/** All this app keeps in the keychain. */
object Keychain {
  fun clear() {
    dictionary(kSecClass to kSecClassKey) { SecItemDelete(it) }
    dictionary(kSecClass to kSecClassGenericPassword) { SecItemDelete(it) }
  }
}

/** Short secrets, readable only on this device; they are in no copy that another one could open. */
object KeychainText {
  fun read(name: String): String? = withText(name) { account ->
    dictionary(kSecClass to kSecClassGenericPassword, kSecAttrAccount to account, kSecReturnData to kCFBooleanTrue) { query ->
      memScoped {
        val found = alloc<CFTypeRefVar>()
        if (SecItemCopyMatching(query, found.ptr) != errSecSuccess) null
        else (CFBridgingRelease(found.value) as? NSData)?.toByteArray()?.decodeToString()
      }
    }
  }

  fun write(name: String, text: String): Boolean {
    delete(name)
    return withText(name) { account ->
      withData(text.encodeToByteArray()) { value ->
        dictionary(
          kSecClass to kSecClassGenericPassword,
          kSecAttrAccount to account,
          kSecValueData to value,
          kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        ) { SecItemAdd(it, null) == errSecSuccess }
      }
    }
  }

  fun delete(name: String) {
    withText(name) { account ->
      dictionary(kSecClass to kSecClassGenericPassword, kSecAttrAccount to account) { SecItemDelete(it) }
    }
  }

  private inline fun <R> withText(text: String, block: (CFTypeRef) -> R): R {
    val value = CFBridgingRetain(text)!!
    try { return block(value) } finally { CFRelease(value) }
  }
}

class KeyPairGenerator private constructor() {
  private lateinit var alias: String

  fun initialize(spec: AlgorithmParameterSpec) {
    alias = (spec as android.security.keystore.KeyGenParameterSpec).alias
  }

  fun generateKeyPair() = memScoped {
    val size = CFBridgingRetain(NSNumber(int = 256))
    val error = alloc<CFErrorRefVar>()
    try {
      withData(alias.encodeToByteArray()) { tag ->
        dictionary(
          kSecAttrIsPermanent to kCFBooleanTrue,
          kSecAttrApplicationTag to tag,
          kSecAttrAccessible to kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        ) { own ->
          dictionary(
            kSecAttrKeyType to kSecAttrKeyTypeECSECPrimeRandom,
            kSecAttrKeySizeInBits to size,
            kSecPrivateKeyAttrs to own
          ) { attributes ->
            val key = SecKeyCreateRandomKey(attributes, error.ptr)
              ?: throw GeneralSecurityException("No key was made: ${CFBridgingRelease(error.value)}")
            CFRelease(key)
          }
        }
      }
    } finally {
      CFRelease(size)
    }
  }

  companion object {
    fun getInstance(algorithm: String, provider: String) = KeyPairGenerator()
  }
}

private inline fun <R> withData(bytes: ByteArray, block: (CFDataRef) -> R): R {
  @Suppress("UNCHECKED_CAST")
  val data = CFBridgingRetain(bytes.toNSData()) as CFDataRef
  try { return block(data) } finally { CFRelease(data) }
}

private inline fun <R> dictionary(vararg entries: Pair<CFStringRef?, CFTypeRef?>, block: (CFDictionaryRef) -> R): R {
  val d = CFDictionaryCreateMutable(null, entries.size.convert(), kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)!!
  try {
    for ((key, value) in entries) CFDictionaryAddValue(d, key, value)
    return block(d)
  } finally {
    CFRelease(d)
  }
}
