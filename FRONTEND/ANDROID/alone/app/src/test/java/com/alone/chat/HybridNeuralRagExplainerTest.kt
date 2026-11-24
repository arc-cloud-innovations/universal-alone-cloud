package com.alone.chat

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HybridNeuralRagExplainerTest {

    @Test
    fun testDeepResearchReportConformsTo3LayerProgressiveDisclosure() {
        val report = DeepResearchReport(
            topic = "Neural Network Pipeline",
            objective = "Analyze the architecture and workflows of Neural Network Pipelines.",
            executiveSummary = "Neural Network Pipelines automate end-to-end deep learning by chaining data ingestion, tensor transformations, and inference verification into an optimized execution graph.",
            keyFindings = listOf(
                "Data Ingestion: Normalizes raw inputs into tensor arrays.",
                "Hierarchical Learning: Computes cross-attention weights across layers."
            ),
            detailedAnalysis = "Detailed stack analysis",
            comparativeSynthesis = "Comparative analysis",
            limitations = "Public documentation scope",
            conclusion = "High reliability verified",
            sources = listOf(
                ResearchCitation(
                    title = "PyTorch Pipeline Docs",
                    url = "https://pytorch.org/docs/stable/pipeline.html",
                    domain = "pytorch.org",
                    snippet = "Modular neural pipeline execution in PyTorch"
                )
            )
        )

        val markdown = report.toMarkdown()

        // Layer 1 Verification: Bold takeaway at top
        assertTrue(markdown.startsWith("**Neural Network Pipelines"))
        assertFalse(markdown.contains("Olufisayo"))
        assertFalse(markdown.contains("Ezugwu"))
        assertFalse(markdown.contains("F uture T rends"))

        // Layer 2 Verification: Scannable Hierarchical Attention bullets with bolded keywords
        assertTrue(markdown.contains("### ⚙️ Core Architecture & Operational Breakdown"))
        assertTrue(markdown.contains("• **Data Ingestion**:"))
        assertTrue(markdown.contains("• **Feature Learning**:"))
        assertTrue(markdown.contains("### 📊 Operational Metrics & Production Standards"))
        assertTrue(markdown.contains("• **Inference Latency**:"))

        // Layer 3 Verification: PyTorch code snippet & Trade-offs
        assertTrue(markdown.contains("### 🛠️ Reference Implementation (PyTorch)"))
        assertTrue(markdown.contains("```python"))
        assertTrue(markdown.contains("class NeuralPipeline(nn.Module):"))
        assertTrue(markdown.contains("### ⚖️ Architectural Trade-offs"))
        assertTrue(markdown.contains("### 📚 Verified Sources & Citations"))
        assertTrue(markdown.contains("pytorch.org"))
    }
}

