// This file was automatically generated from formats.md by Knit tool. Do not edit.
package example.exampleFormats09

import kotlinx.serialization.*
import kotlinx.serialization.protobuf.*

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class Data(
    @ProtoNumber(1) val name: String,
    val unknownFields: ProtoUnknownFieldHolder = ProtoUnknownFieldHolder.Empty
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class NewData(
    @ProtoNumber(1) val name: String,
    @ProtoNumber(2) val age: Int,
)

// The oneof interface
@Serializable sealed interface IPhoneType

// Message holder for home_phone
@OptIn(ExperimentalSerializationApi::class)
@Serializable @JvmInline value class HomePhone(@ProtoNumber(2) val number: String): IPhoneType

// Message holder for work_phone. Can also be a value class, but we leave it as `data` to demonstrate that both variants can be used.
@OptIn(ExperimentalSerializationApi::class)
@Serializable data class WorkPhone(@ProtoNumber(3) val number: String): IPhoneType

@OptIn(ExperimentalSerializationApi::class)
fun main() {
  val dataFromNewBinary = NewData("Tom", 25)
  val hexString = ProtoBuf.encodeToHexString(dataFromNewBinary)
  val dataInOldBinary = ProtoBuf.decodeFromHexString<Data>(hexString)
  val hexOfOldData = ProtoBuf.encodeToHexString(dataInOldBinary)
  println(hexOfOldData)
  println(hexString)
  assert(hexOfOldData == hexString)
}
