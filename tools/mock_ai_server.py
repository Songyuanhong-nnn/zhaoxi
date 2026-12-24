"""Local OpenAI-compatible mock for UI verification only (not used in production)."""
from http.server import BaseHTTPRequestHandler, HTTPServer
import json

PORT = 8765


class Handler(BaseHTTPRequestHandler):
    def _cors(self):
        self.send_header("Access-Control-Allow-Origin", "*")
        self.send_header("Access-Control-Allow-Headers", "*")
        self.send_header("Access-Control-Allow-Methods", "POST, OPTIONS")

    def do_OPTIONS(self):
        self.send_response(204)
        self._cors()
        self.end_headers()

    def do_GET(self):
        body = json.dumps({"ok": True, "models": ["zhaoxi-mock"]}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self._cors()
        self.end_headers()
        self.wfile.write(body)

    def do_POST(self):
        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length)
        try:
            req = json.loads(raw.decode("utf-8"))
        except Exception:
            req = {}
        messages = req.get("messages", [])
        system = next((m.get("content", "") for m in messages if m.get("role") == "system"), "")
        user = next((m.get("content", "") for m in messages if m.get("role") == "user"), "")
        title = ""
        for line in user.splitlines():
            if line.startswith("标题："):
                title = line[3:].strip()
        if "连接测试" in system:
            content = "连接成功"
        elif "任务规划助手" in system:
            content = (
                f"目标：把「{title or '这件事'}」拆成今天就能开始的小步，并在截止前留出一次检查。\n\n"
                "行动步骤：\n"
                "1. 用 10 分钟写下最终要交出的结果（1 页提纲 / 1 段可检查的文字），明确完成标准。\n"
                "2. 列出 3 个最关键的资料或题目来源，只保留与完成标准直接相关的部分。\n"
                "3. 用 30 分钟做出第一版草稿，先求完整再求好看，卡住的地方先留标记。\n"
                "4. 隔 10 分钟回看一遍，补齐标记处，并检查时间、对象与格式是否遗漏。\n"
                "5. 提前半天完成最终检查，留出 20 分钟缓冲再提交或通知相关对象。\n\n"
                "建议时间：今天先完成第 1–3 步（约 50 分钟）；截止前 1 天完成第 4 步；截止前半天完成第 5 步。\n\n"
                "容易踩的坑：\n"
                "· 一开始就追求完美排版，导致正文迟迟没动笔 —— 先完成粗稿再美化。\n"
                "· 忽略对象与交付方式 —— 提交前确认发给谁、用什么格式、是否需要回复确认。"
            )
        elif "学科助教" in system:
            content = (
                f"题目在考什么：「{title or '这项作业'}」核心考查的是把已知条件转化为可验证的步骤，而不是套公式。\n\n"
                "思路与关键方法：\n"
                "1. 先圈出题目给出的条件与要求，区分已知量、未知量和约束。\n"
                "2. 找到连接已知与未知的核心关系（定义、公式或实验原理），写出一般形式。\n"
                "3. 代入或变形时逐步写清依据，避免跳步；每一步都检查单位或取值范围。\n\n"
                "分步演示：\n"
                "第 1 步：设未知量并标明单位。\n"
                "第 2 步：根据核心关系列式，整理成标准形式。\n"
                "第 3 步：求解并回代检验，说明结果的实际意义。\n\n"
                "自检问题：\n"
                "1. 如果把题目中的一个条件改掉，哪一步会变？\n"
                "2. 不看答案，能否用自己的话讲清每一步为什么成立？"
            )
        else:
            content = (
                f"目标与完成标准：围绕「{title or '这件事'}」在截止前完成一个可交付、可检查的结果，并保证相关对象收到明确信息。\n\n"
                "阶段里程碑：\n"
                "阶段 1（第 1 天）：明确结果与边界——写下交付物、对象、截止时间，列出 3 件必须完成的事。\n"
                "阶段 2（第 2–3 天）：完成主体工作——每天安排 1 个 45 分钟的专注时段，先做出可检查的版本。\n"
                "阶段 3（截止前 1 天）：检查与修订——对照完成标准逐项核对，补齐遗漏。\n"
                "阶段 4（截止当天）：交付与确认——按约定方式提交或通知对象，并记录反馈。\n\n"
                "本周行动清单：\n"
                "· 周一：准备资料，确定第一版结构。\n"
                "· 周二 / 周三：完成主体内容，每次结束后留 3 行进度记录。\n"
                "· 周四：对照标准自查，修正最影响结果的两个问题。\n"
                "· 周五：提交或通知，并预约下一次复盘。\n\n"
                "复盘节点与风险预案：\n"
                "· 每晚用 5 分钟回顾：完成了什么、卡在哪里、明天第一步做什么。\n"
                "· 风险 1：时间被临时事务挤占 —— 预案：把专注时段提前到当天最早的可控时间。\n"
                "· 风险 2：对象临时变更要求 —— 预案：先确认最关键的一条要求，再决定是否返工。"
            )
        resp = {
            "id": "chatcmpl-mock",
            "object": "chat.completion",
            "model": req.get("model", "zhaoxi-mock"),
            "choices": [{"index": 0, "message": {"role": "assistant", "content": content}, "finish_reason": "stop"}],
            "usage": {"prompt_tokens": 120, "completion_tokens": 260, "total_tokens": 380},
        }
        body = json.dumps(resp, ensure_ascii=False).encode("utf-8")
        self.send_response(200)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(body)))
        self._cors()
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, fmt, *args):
        print("mock-ai", self.address_string(), fmt % args, flush=True)


if __name__ == "__main__":
    HTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
