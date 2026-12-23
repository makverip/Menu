package java.security.spec

interface AlgorithmParameterSpec
class X509EncodedKeySpec(val encoded: ByteArray)
class ECGenParameterSpec(val name: String) : AlgorithmParameterSpec
