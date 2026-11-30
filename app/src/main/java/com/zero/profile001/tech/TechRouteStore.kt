package com.zero.profile001.tech

/** 轻量全局存储：缓存最近一次说明书知识与 manual_id。 */

object TechRouteKnowledgeStore {
    @Volatile
    var latestKnowledge: StructuredManualKnowledge? = null

    @Volatile
    var latestManualId: String? = null
}
