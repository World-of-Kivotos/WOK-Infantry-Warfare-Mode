package com.wok.commandersupport.cluster;

import com.wok.commandersupport.WokCommanderSupportMod;
import com.wok.infantry.support.adapter.SupportSpawnException;

/**
 * Failure classification of the cluster bomb strike, following {@code ArtilleryFailures}: anything
 * that fails before the dispenser opens returns the cooldown, a fault after that trips the module
 * without a refund.
 */
final class ClusterFailures {
    private static final String EXPLOSION_INTERFACE_MESSAGE = "卓越前线爆炸接口不可用";
    private static final String TARGET_OUTSIDE_BORDER_MESSAGE = "目标点已超出世界边界";
    private static final String RELEASE_BLOCKED_MESSAGE = "目标上空撒布区域未加载，需有友军靠近目标";
    private static final String BOMBLET_FAILED_MESSAGE = "集束炸弹未能投送";
    private static final String EXECUTION_BROKEN_MESSAGE = "集束炸弹执行异常";

    private ClusterFailures() {
    }

    /** The explosion backend is missing or its interface no longer resolves. */
    static SupportSpawnException explosionUnavailable(Throwable cause) {
        return SupportSpawnException.providerBroken(EXPLOSION_INTERFACE_MESSAGE, cause, true);
    }

    /** Step 0 only: the call point is outside the world border, so nothing can be delivered. */
    static SupportSpawnException targetOutsideBorder() {
        return SupportSpawnException.notDelivered(TARGET_OUTSIDE_BORDER_MESSAGE);
    }

    /** Step 0 only: the release column is not loaded, so the dispenser cannot open. */
    static SupportSpawnException releaseBlocked() {
        return SupportSpawnException.notDelivered(RELEASE_BLOCKED_MESSAGE);
    }

    /** A bomblet could not be created after the release began. */
    static SupportSpawnException bombletFailed(Throwable cause) {
        return SupportSpawnException.providerBroken(BOMBLET_FAILED_MESSAGE, cause, false);
    }

    /** Any other fault after the release began. */
    static SupportSpawnException executionBroken(Throwable cause) {
        WokCommanderSupportMod.LOGGER.error("Cluster bomb strike failed after its release",
                cause);
        return SupportSpawnException.providerBroken(EXECUTION_BROKEN_MESSAGE, cause, false);
    }
}
