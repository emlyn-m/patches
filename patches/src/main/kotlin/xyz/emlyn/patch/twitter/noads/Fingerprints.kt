package xyz.emlyn.patch.twitter.noads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.string


object UrtTimelinePostFingerprint : Fingerprint(
    name = "toString",
    filters = listOf(
        string("UrtTimelinePost(postResult=")
    )
)

object UrtTimelineRtbImageAdFingerprint : Fingerprint(
    name = "toString",
    filters = listOf(
        string("UrtTimelineRtbImageAd(advertiserAvatarImageUrl=")
    )
)

object TimelinePromotedMetadataFingerprint : Fingerprint(
    name = "toString",
    filters = listOf(
        string("TimelinePromotedMetadata(impressionId=")
    )
)
