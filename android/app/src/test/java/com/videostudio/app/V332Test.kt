package com.videostudio.app

import com.videostudio.app.cloud.CloudMake
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/** 3.32: background-proof jobs and the free cloud phone. */
class V332Test {
    @Test fun cloudFilesInRepoMatchTheApp() {
        // android/cloud/ holds readable copies of what the app writes into the owner's cloud repository.
        val yml = File("../cloud/make.yml"); val sh = File("../cloud/make.sh")
        if (System.getenv("WRITE_CLOUD") == "1") { yml.writeText(CloudMake.WORKFLOW_YML); sh.writeText(CloudMake.MAKE_SH) }
        assertEquals(CloudMake.WORKFLOW_YML, yml.readText())
        assertEquals(CloudMake.MAKE_SH, sh.readText())
    }
}
