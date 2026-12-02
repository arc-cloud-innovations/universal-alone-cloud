package com.alone

import com.alone.agent.device.ActionRiskPolicy
import com.alone.agent.device.RiskLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceControlAgentTest {

    @Test
    fun testRiskLevels() {
        assertEquals(RiskLevel.LOW, ActionRiskPolicy.evaluateRisk("BatteryInfoTool", "GET_PERCENTAGE"))
        assertEquals(RiskLevel.LOW, ActionRiskPolicy.evaluateRisk("FlashlightTool", "TURN_ON"))
        assertEquals(RiskLevel.LOW, ActionRiskPolicy.evaluateRisk("BrightnessTool", "SET"))
        assertEquals(RiskLevel.LOW, ActionRiskPolicy.evaluateRisk("VolumeTool", "INCREASE"))
        assertEquals(RiskLevel.MEDIUM, ActionRiskPolicy.evaluateRisk("WiFiTool", "TURN_ON"))
        assertEquals(RiskLevel.MEDIUM, ActionRiskPolicy.evaluateRisk("BluetoothTool", "TURN_ON"))
        assertEquals(RiskLevel.MEDIUM, ActionRiskPolicy.evaluateRisk("DoNotDisturbTool", "TURN_ON"))
    }
}
