# Fruit & vegetable photo model

Rebuilds `app/src/main/assets/ml/produce_*` (offline photo recognition).

1. Create a Python 3.11 venv: `pip install ai-edge-litert numpy opencv-python-headless requests`
2. Put next to these scripts:
   - `dl/mobilenet_v3_large.tflite`, the [MediaPipe image embedder](https://storage.googleapis.com/mediapipe-models/image_embedder/mobilenet_v3_large/float32/latest/mobilenet_v3_large.tflite) (Apache 2.0)
   - `gsd/GroceryStoreDataset-master/`, from [GroceryStoreDataset](https://github.com/marcusklasson/GroceryStoreDataset) (MIT)
3. `python fetch_commons.py` downloads Wikimedia Commons thumbnails per class into `commons/`
4. `python train.py out` embeds every photo plus 6 "bad phone camera" augmentations, caches `features.npz`
5. `python heads.py out` compares linear vs MLP heads and writes the best `out/ml/produce_head.bin`
6. Copy `out/ml/*` into `app/src/main/assets/ml/`

Head file format: `SPH1` = linear `[C][D]` weights + bias; `SPH2` = MLP `[H][D]`, `[H]`, `[C][H]`, `[C]` (little-endian float32).
The app averages three centre crops and adds nearest-neighbour votes from the user's confirmed photos.
