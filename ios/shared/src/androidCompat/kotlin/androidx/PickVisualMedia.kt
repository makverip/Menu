package androidx.activity.result

import androidx.activity.result.contract.ActivityResultContracts

/** What the photo picker is asked for; the iPhone's picker shows photos only. */
class PickVisualMediaRequest(val mediaType: ActivityResultContracts.PickVisualMedia.VisualMediaType)
