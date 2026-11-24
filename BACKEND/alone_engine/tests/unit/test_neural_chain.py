"""ALONE AI — Neural Chain Unit & Integration Tests.

Validates Neural Chain creation, node progression, User UID scoping,
Supabase store resilience, and FastAPI endpoint execution.
"""

import sys
import os
import unittest
import asyncio

# Setup paths
CURRENT_DIR = os.path.dirname(os.path.abspath(__file__))
ENGINE_ROOT = os.path.dirname(os.path.dirname(CURRENT_DIR))
if ENGINE_ROOT not in sys.path:
    sys.path.insert(0, ENGINE_ROOT)

from core.neural_chain import (
    NeuralChainCreate,
    NeuralChainEngine,
    NeuralChainRecord,
    NeuralChainStatus,
    NeuralChainTree,
    NeuralExecuteRequest,
    NeuralNodeRecord,
    NeuralNodeStatus,
    NeuralNodeType,
    SupabaseNeuralChainStore,
)
from fastapi.testclient import TestClient
from api.index import app
import api.v1.neural_chain_routes as nc_routes


class TestNeuralChain(unittest.TestCase):

    def setUp(self):
        self.test_user_id = "test-uid-8923-a1b2c3d4e5f6"
        self.store = SupabaseNeuralChainStore()
        # Fast deterministic fallback mode
        self.store._http_request = lambda *args, **kwargs: None
        self.engine = NeuralChainEngine(store=self.store)

    def test_store_local_chain_lifecycle(self):
        """Verify chain creation, node appending, updating and finalization."""
        chain = self.store.create_chain(
            user_id=self.test_user_id,
            title="Refactor Architecture Plan",
            goal="Analyze codebase and execute full neural chain",
            model_id="stone-neural-1",
        )
        self.assertIsNotNone(chain.id)
        self.assertEqual(chain.user_id, self.test_user_id)
        self.assertEqual(chain.status, NeuralChainStatus.INITIALIZING)

        # Append node
        node = self.store.append_node(
            chain_id=chain.id,
            user_id=self.test_user_id,
            node_type=NeuralNodeType.PERCEPTION,
            title="Context Analysis",
            thought_chain="Analyzing context",
        )
        self.assertIsNotNone(node.id)
        self.assertEqual(node.chain_id, chain.id)
        self.assertEqual(node.status, NeuralNodeStatus.RUNNING)

        # Update node
        updated = self.store.update_node(
            node_id=node.id,
            user_id=self.test_user_id,
            status=NeuralNodeStatus.COMPLETED,
            execution_result={"outcome": "SUCCESS"},
            confidence=0.99,
            latency_ms=45,
        )
        self.assertTrue(updated)

        # Finalize chain
        finalized = self.store.finalize_chain(
            chain_id=chain.id,
            user_id=self.test_user_id,
            status=NeuralChainStatus.COMPLETED,
            result_summary={"status": "DONE"},
        )
        self.assertTrue(finalized)

        # Get tree
        tree = self.store.get_chain_tree(chain_id=chain.id, user_id=self.test_user_id)
        self.assertIsNotNone(tree)
        self.assertEqual(tree.chain.status, NeuralChainStatus.COMPLETED)
        self.assertEqual(len(tree.nodes), 1)
        self.assertEqual(tree.nodes[0].status, NeuralNodeStatus.COMPLETED)

    def test_engine_autonomous_execution(self):
        """Verify autonomous execution of multi-step neural chain."""
        req = NeuralExecuteRequest(
            goal="Design neural chain across ALONE system",
            root_prompt="make plan than try to implement it everywhere",
            context={"device": "android", "env": "cloud"},
            deep_reasoning=True,
            enable_memory_recall=True,
        )

        tree = asyncio.run(
            self.engine.execute_chain(
                request=req,
                user_id=self.test_user_id,
            )
        )

        self.assertIsNotNone(tree)
        self.assertEqual(tree.chain.user_id, self.test_user_id)
        self.assertEqual(tree.chain.status, NeuralChainStatus.COMPLETED)
        self.assertGreaterEqual(len(tree.nodes), 5)
        for node in tree.nodes:
            self.assertEqual(node.status, NeuralNodeStatus.COMPLETED)

    def test_api_endpoints_with_mock_auth(self):
        """Verify FastAPI REST endpoints with Supabase Auth extraction."""
        client = TestClient(app)

        # Patch store in router to run in fast fallback mode
        orig_router_http = nc_routes.store._http_request
        nc_routes.store._http_request = lambda *args, **kwargs: None

        # Mock auth in api.index
        import api.index as api_mod
        orig_extract = api_mod.extract_supabase_user
        api_mod.extract_supabase_user = lambda auth, required=False: {
            "authenticated": True,
            "user_id": self.test_user_id,
            "email": "tester@alone.ai",
            "tier": "Pro",
        }

        try:
            # 1. Execute chain via REST
            resp = client.post(
                "/v1/neural/chain/execute",
                json={
                    "goal": "Test API route neural chain",
                    "deep_reasoning": True,
                },
                headers={"Authorization": "Bearer fake-test-jwt"},
            )
            self.assertEqual(resp.status_code, 200)
            data = resp.json()
            self.assertEqual(data["chain"]["user_id"], self.test_user_id)
            self.assertEqual(data["chain"]["status"], "COMPLETED")
            chain_id = data["chain"]["id"]

            # 2. Get chain tree
            get_resp = client.get(
                f"/v1/neural/chain/{chain_id}",
                headers={"Authorization": "Bearer fake-test-jwt"},
            )
            self.assertEqual(get_resp.status_code, 200)
            tree_data = get_resp.json()
            self.assertEqual(tree_data["chain"]["id"], chain_id)

            # 3. List user chains
            list_resp = client.get(
                "/v1/neural/chains",
                headers={"Authorization": "Bearer fake-test-jwt"},
            )
            self.assertEqual(list_resp.status_code, 200)
            chains = list_resp.json()
            self.assertIsInstance(chains, list)
            self.assertGreaterEqual(len(chains), 1)

            # 4. Stone Chat neural query integration
            chat_resp = client.post(
                "/stone/chat",
                json={
                    "prompt": "can u execute neural chain for this goal",
                    "stream": False,
                },
                headers={"Authorization": "Bearer fake-test-jwt"},
            )
            self.assertEqual(chat_resp.status_code, 200)
            chat_json = chat_resp.json()
            self.assertIn("ALONE Neural Chain Executed Successfully", chat_json["answer"])
            self.assertIn(self.test_user_id, chat_json["answer"])

        finally:
            api_mod.extract_supabase_user = orig_extract
            nc_routes.store._http_request = orig_router_http


if __name__ == "__main__":
    unittest.main()
