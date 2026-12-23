import Foundation
import Shared
import TensorFlowLiteC

/// The fruit and vegetable model of the Android app, run by the same TensorFlow Lite.
final class ProduceModel: NSObject, TensorModel {
  private let bytes: NSData  // TensorFlow Lite reads the model from here for as long as it lives.
  private let model: OpaquePointer
  private let interpreter: OpaquePointer

  init?(bytes: Data, threads: Int32) {
    self.bytes = bytes as NSData
    guard let model = TfLiteModelCreate(self.bytes.bytes, self.bytes.length) else { return nil }
    let options = TfLiteInterpreterOptionsCreate()
    defer { TfLiteInterpreterOptionsDelete(options) }
    TfLiteInterpreterOptionsSetNumThreads(options, threads)
    guard let interpreter = TfLiteInterpreterCreate(model, options) else {
      TfLiteModelDelete(model)
      return nil
    }
    self.model = model
    self.interpreter = interpreter
    super.init()
    guard TfLiteInterpreterAllocateTensors(interpreter) == kTfLiteOk else { return nil }
  }

  deinit {
    TfLiteInterpreterDelete(interpreter)
    TfLiteModelDelete(model)
  }

  func run(input: Data) -> Data? {
    let picture = input as NSData
    guard
      let tensor = TfLiteInterpreterGetInputTensor(interpreter, 0),
      TfLiteTensorCopyFromBuffer(tensor, picture.bytes, picture.length) == kTfLiteOk,
      TfLiteInterpreterInvoke(interpreter) == kTfLiteOk,
      let result = TfLiteInterpreterGetOutputTensor(interpreter, 0),
      let numbers = NSMutableData(length: TfLiteTensorByteSize(result)),
      TfLiteTensorCopyToBuffer(result, numbers.mutableBytes, numbers.length) == kTfLiteOk
    else { return nil }
    return numbers as Data
  }
}
