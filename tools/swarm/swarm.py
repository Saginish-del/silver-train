#!/usr/bin/env python3
"""Lightweight parallel multi-agent orchestrator for local gemini-router.

Python 3.12+, zero external dependencies (pure stdlib).
"""

from __future__ import annotations

import argparse
import asyncio
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass, field
import http.client
import json
import os
from pathlib import Path, PurePosixPath
import random
import socket
import ssl
import sys
import tempfile
import time
import urllib.parse
import uuid

DEFAULT_ROUTER_URL = "http://127.0.0.1:4000"
DEFAULT_MODEL = "gemini-3.5-flash-lite"
DEFAULT_TIMEOUT_SEC = 120.0
DEFAULT_MAX_RETRIES = 3
RETRYABLE_STATUSES = frozenset({429, 502, 503, 504})
READ_CHUNK_BYTES = 65536
_PROCESS_UMASK = os.umask(0o022)
os.umask(_PROCESS_UMASK)

WORKER_SYSTEM_INSTRUCTION = (
    "You are an autonomous senior software engineering worker inside a parallel build swarm.\n"
    "Follow the task specification strictly and generate complete, production-ready file contents "
    "(no placeholders, no TODO stubs, no ellipses).\n\n"
    "CRITICAL OUTPUT FORMAT RULES:\n"
    "1. Respond ONLY with a single raw JSON object mapping filepath -> file content string:\n"
    '   {"path/to/file.ext": "full file content as UTF-8 string"}\n'
    "2. Do NOT wrap the JSON in markdown fences and do NOT add commentary outside the JSON object.\n"
    "3. Every key MUST exactly match one of the paths listed in ALLOWED_OUTPUT_FILES.\n"
    "4. Every value MUST be a string (even if the generated file itself is JSON/YAML/TOML, "
    "serialize its text content as a JSON string)."
)


class PlanValidationError(Exception):
    """Raised before execution starts when tasks.json is invalid or has conflicts."""


class WorkerExecutionError(Exception):
    """Raised when an individual worker fails API execution, validation, or file write."""


@dataclass(slots=True, frozen=True)
class AllowedOutput:
    declared: str
    normalized: str
    target_path: Path
    jail_root: Path


@dataclass(slots=True, frozen=True)
class ContextInput:
    declared: str
    source_path: Path


@dataclass(slots=True, frozen=True)
class WorkerSpec:
    id: str
    model: str
    prompt: str
    context_files: list[ContextInput]
    output_files: list[AllowedOutput]
    output_lookup: dict[str, AllowedOutput]


@dataclass(slots=True)
class WorkerResult:
    worker_id: str
    model: str
    ok: bool
    elapsed_sec: float
    attempts: int = 1
    written_files: list[tuple[str, int]] = field(default_factory=list)
    error: str | None = None


class IPv4HTTPConnection(http.client.HTTPConnection):
    """HTTPConnection strictly pinned to IPv4 (AF_INET)."""

    def connect(self) -> None:
        infos = socket.getaddrinfo(
            self.host,
            self.port,
            socket.AF_INET,
            socket.SOCK_STREAM,
        )
        if not infos:
            raise OSError(f"No IPv4 address resolved for {self.host}:{self.port}")

        last_err: OSError | None = None
        for family, socktype, proto, _, sockaddr in infos:
            sock: socket.socket | None = None
            try:
                sock = socket.socket(family, socktype, proto)
                if self.timeout is not socket._GLOBAL_DEFAULT_TIMEOUT:
                    sock.settimeout(self.timeout)
                sock.connect(sockaddr)
                self.sock = sock
                return
            except OSError as exc:
                last_err = exc
                if sock is not None:
                    sock.close()
        assert last_err is not None
        raise last_err


class IPv4HTTPSConnection(http.client.HTTPSConnection):
    """HTTPSConnection strictly pinned to IPv4 (AF_INET)."""

    def connect(self) -> None:
        IPv4HTTPConnection.connect(self)
        self.sock = self._context.wrap_socket(self.sock, server_hostname=self.host)


@dataclass(slots=True, frozen=True)
class HTTPResponseData:
    status: int
    headers: dict[str, str]
    body: bytes


def _has_dotdot(raw: str) -> bool:
    if "\x00" in raw:
        return True
    posix_parts = PurePosixPath(raw.replace("\\", "/")).parts
    native_parts = Path(raw).parts
    return ".." in posix_parts or ".." in native_parts


def _check_no_symlinks_in_chain(target: Path, jail_root: Path) -> None:
    """Reject any symlink along target or its existing ancestors under jail_root."""
    try:
        rel = target.relative_to(jail_root)
    except ValueError as exc:
        raise WorkerExecutionError(
            f"Path {target} escapes allowed root {jail_root}"
        ) from exc

    cur = jail_root
    if cur.exists() and cur.is_symlink():
        raise WorkerExecutionError(f"Jail root is a symlink: {cur}")
    for part in rel.parts:
        cur = cur / part
        if cur.is_symlink():
            raise WorkerExecutionError(f"Refusing to traverse or overwrite symlink: {cur}")


def resolve_allowed_output(
    raw_path: str,
    workdir: Path,
    *,
    strict_workdir_jail: bool,
    worker_id: str,
) -> AllowedOutput:
    if not isinstance(raw_path, str) or not raw_path.strip():
        raise PlanValidationError(
            f"Worker '{worker_id}': output_files entries must be non-empty strings."
        )
    if raw_path.endswith(("/", "\\")):
        raise PlanValidationError(
            f"Worker '{worker_id}': output file cannot be a directory path: {raw_path!r}"
        )
    if _has_dotdot(raw_path):
        raise PlanValidationError(
            f"Worker '{worker_id}': path traversal ('..') or NUL forbidden in output_files: {raw_path!r}"
        )

    candidate = Path(raw_path)
    if not candidate.is_absolute():
        abs_no_follow = Path(os.path.abspath(workdir / candidate))
        resolved = (workdir / candidate).resolve()
        if not resolved.is_relative_to(workdir) or resolved == workdir:
            raise PlanValidationError(
                f"Worker '{worker_id}': output path {raw_path!r} escapes workdir {workdir}"
            )
        if abs_no_follow != resolved:
            raise PlanValidationError(
                f"Worker '{worker_id}': symlink traversal detected in output path {raw_path!r}"
            )
        jail_root = workdir
        normalized = resolved.relative_to(workdir).as_posix()
    else:
        abs_no_follow = Path(os.path.abspath(candidate))
        resolved = candidate.resolve()
        if resolved == Path("/"):
            raise PlanValidationError(
                f"Worker '{worker_id}': invalid root output path {raw_path!r}"
            )
        if abs_no_follow != resolved:
            raise PlanValidationError(
                f"Worker '{worker_id}': symlink component forbidden in output path {raw_path!r}"
            )
        if strict_workdir_jail:
            if not resolved.is_relative_to(workdir) or resolved == workdir:
                raise PlanValidationError(
                    f"Worker '{worker_id}': output path {raw_path!r} is outside --workdir {workdir}"
                )
            jail_root = workdir
        else:
            jail_root = resolved.parent
        normalized = PurePosixPath(raw_path).as_posix()

    if resolved.exists() and resolved.is_dir():
        raise PlanValidationError(
            f"Worker '{worker_id}': output path points to an existing directory: {resolved}"
        )
    if resolved.is_symlink():
        raise PlanValidationError(
            f"Worker '{worker_id}': output path points to an existing symlink: {resolved}"
        )

    return AllowedOutput(
        declared=raw_path,
        normalized=normalized,
        target_path=resolved,
        jail_root=jail_root,
    )


def resolve_context_input(raw_path: str, workdir: Path, worker_id: str) -> ContextInput:
    if not isinstance(raw_path, str) or not raw_path.strip():
        raise PlanValidationError(
            f"Worker '{worker_id}': context_files entries must be non-empty strings."
        )
    if "\x00" in raw_path:
        raise PlanValidationError(
            f"Worker '{worker_id}': invalid NUL byte in context_files entry."
        )
    candidate = Path(raw_path)
    source = (candidate if candidate.is_absolute() else (workdir / candidate)).resolve()
    if not source.exists():
        raise PlanValidationError(
            f"Worker '{worker_id}': context file not found: {raw_path!r} (resolved: {source})"
        )
    if not source.is_file():
        raise PlanValidationError(
            f"Worker '{worker_id}': context path is not a regular file: {raw_path!r} ({source})"
        )
    return ContextInput(declared=raw_path, source_path=source)


def load_and_validate_plan(
    plan_path: Path,
    cli_workdir: Path | None,
    default_model: str,
) -> tuple[Path, list[WorkerSpec]]:
    if not plan_path.is_file():
        raise PlanValidationError(f"Plan file not found: {plan_path}")

    try:
        raw_data = json.loads(plan_path.read_text(encoding="utf-8"))
    except json.JSONDecodeError as exc:
        raise PlanValidationError(f"Invalid JSON in {plan_path}: {exc}") from exc

    plan_workdir: str | None = None
    plan_default_model = default_model

    if isinstance(raw_data, list):
        raw_workers = raw_data
    elif isinstance(raw_data, dict):
        if "workdir" in raw_data and raw_data["workdir"] is not None:
            if not isinstance(raw_data["workdir"], str) or not raw_data["workdir"].strip():
                raise PlanValidationError("Top-level 'workdir' in plan must be a non-empty string.")
            plan_workdir = raw_data["workdir"]
        if "default_model" in raw_data and raw_data["default_model"]:
            if not isinstance(raw_data["default_model"], str):
                raise PlanValidationError("Top-level 'default_model' must be a string.")
            plan_default_model = raw_data["default_model"].strip()
        if "workers" in raw_data:
            raw_workers = raw_data["workers"]
        elif "tasks" in raw_data:
            raw_workers = raw_data["tasks"]
        else:
            raise PlanValidationError(
                "Plan JSON object must contain a 'workers' (or 'tasks') array, or be a top-level JSON array."
            )
    else:
        raise PlanValidationError("Plan JSON must be an array of worker objects.")

    if not isinstance(raw_workers, list) or not raw_workers:
        raise PlanValidationError("Plan must contain a non-empty array of workers.")

    strict_workdir_jail = cli_workdir is not None or plan_workdir is not None
    if cli_workdir is not None:
        workdir = cli_workdir.resolve()
    elif plan_workdir is not None:
        p = Path(plan_workdir)
        workdir = (p if p.is_absolute() else (plan_path.parent / p)).resolve()
    else:
        workdir = Path.cwd().resolve()

    seen_ids: set[str] = set()
    # Map canonical target_path -> list of (worker_id, declared_path) for conflict check
    owners_by_target: dict[Path, list[tuple[str, str]]] = {}
    workers: list[WorkerSpec] = []

    for idx, item in enumerate(raw_workers):
        if not isinstance(item, dict):
            raise PlanValidationError(f"Worker at index {idx} must be a JSON object.")

        wid = item.get("id")
        if not isinstance(wid, str) or not wid.strip():
            raise PlanValidationError(f"Worker at index {idx} is missing a non-empty string 'id'.")
        wid = wid.strip()
        if wid in seen_ids:
            raise PlanValidationError(f"Duplicate worker id detected: '{wid}'.")
        seen_ids.add(wid)

        raw_model = item.get("model")
        if raw_model is None or (isinstance(raw_model, str) and not raw_model.strip()):
            model = plan_default_model
        elif isinstance(raw_model, str):
            model = raw_model.strip().removeprefix("models/")
        else:
            raise PlanValidationError(f"Worker '{wid}': 'model' must be a string.")

        prompt = item.get("prompt")
        if not isinstance(prompt, str) or not prompt.strip():
            raise PlanValidationError(f"Worker '{wid}': 'prompt' must be a non-empty string.")

        raw_ctx = item.get("context_files", [])
        if raw_ctx is None:
            raw_ctx = []
        if not isinstance(raw_ctx, list):
            raise PlanValidationError(f"Worker '{wid}': 'context_files' must be a list of file paths.")
        ctx_inputs = [resolve_context_input(c, workdir, wid) for c in raw_ctx]

        raw_out = item.get("output_files")
        if not isinstance(raw_out, list) or not raw_out:
            raise PlanValidationError(
                f"Worker '{wid}': 'output_files' must be a non-empty list of file paths."
            )

        out_specs: list[AllowedOutput] = []
        lookup: dict[str, AllowedOutput] = {}
        seen_worker_targets: set[Path] = set()

        for o in raw_out:
            spec = resolve_allowed_output(
                o,
                workdir,
                strict_workdir_jail=strict_workdir_jail,
                worker_id=wid,
            )
            if spec.target_path in seen_worker_targets:
                raise PlanValidationError(
                    f"Worker '{wid}': duplicate path in its own output_files: {o!r} -> {spec.target_path}"
                )
            seen_worker_targets.add(spec.target_path)
            out_specs.append(spec)
            owners_by_target.setdefault(spec.target_path, []).append((wid, spec.declared))

            # Register accepted exact keys for matching worker JSON response
            lookup[spec.declared] = spec
            lookup[PurePosixPath(spec.declared.replace("\\", "/")).as_posix()] = spec
            lookup[spec.normalized] = spec
            if spec.target_path.is_relative_to(workdir):
                lookup[spec.target_path.relative_to(workdir).as_posix()] = spec

        workers.append(
            WorkerSpec(
                id=wid,
                model=model,
                prompt=prompt,
                context_files=ctx_inputs,
                output_files=out_specs,
                output_lookup=lookup,
            )
        )

    # Check cross-worker file conflicts BEFORE running anything
    conflicts: list[str] = []
    for target, owners in owners_by_target.items():
        if len(owners) > 1:
            who = ", ".join(f"{w_id} ({decl!r})" for w_id, decl in owners)
            conflicts.append(f"  - {target}: claimed by {who}")

    if conflicts:
        raise PlanValidationError(
            "Output file conflict detected across workers (aborting before start):\n"
            + "\n".join(conflicts)
        )

    return workdir, workers


def build_worker_user_prompt(worker: WorkerSpec) -> str:
    sections: list[str] = [f"WORKER_ID: {worker.id}"]

    allowed_list = "\n".join(f"- {o.declared}" for o in worker.output_files)
    sections.append(
        "ALLOWED_OUTPUT_FILES (you may ONLY return keys from this exact list):\n"
        + allowed_list
    )

    if worker.context_files:
        ctx_blocks: list[str] = []
        for ctx in worker.context_files:
            try:
                content = ctx.source_path.read_text(encoding="utf-8")
            except UnicodeDecodeError as exc:
                raise WorkerExecutionError(
                    f"Context file is not valid UTF-8 text: {ctx.declared} ({exc})"
                ) from exc
            ctx_blocks.append(
                f"=== BEGIN CONTEXT FILE: {ctx.declared} ===\n"
                f"{content}\n"
                f"=== END CONTEXT FILE: {ctx.declared} ==="
            )
        sections.append("CONTEXT_FILES:\n\n" + "\n\n".join(ctx_blocks))
    else:
        sections.append("CONTEXT_FILES: (none)")

    example_keys = ", ".join(f'"{o.declared}": "<full file content>"' for o in worker.output_files)
    sections.append(
        f"TASK SPECIFICATION:\n{worker.prompt.strip()}\n\n"
        f"REMINDER: Output ONLY a valid JSON object of the form {{{example_keys}}}."
    )
    return "\n\n".join(sections)


def _post_json_ipv4_sync(
    url: str,
    payload_bytes: bytes,
    headers: dict[str, str],
    timeout_sec: float,
) -> HTTPResponseData:
    """Synchronous IPv4-only HTTP POST with strict wall-clock deadline across connect + stream."""
    parsed = urllib.parse.urlsplit(url)
    scheme = parsed.scheme.lower()
    if scheme not in ("http", "https"):
        raise ValueError(f"Unsupported router URL scheme: {parsed.scheme!r}")
    if not parsed.hostname:
        raise ValueError(f"Router URL missing hostname: {url!r}")

    port = parsed.port or (443 if scheme == "https" else 80)
    path = parsed.path or "/"
    if parsed.query:
        path = f"{path}?{parsed.query}"

    deadline = time.monotonic() + timeout_sec

    def remaining_timeout() -> float:
        rem = deadline - time.monotonic()
        if rem <= 0:
            raise TimeoutError(f"Request timed out after {timeout_sec:.1f}s")
        return rem

    if scheme == "https":
        ctx = ssl.create_default_context()
        conn: http.client.HTTPConnection = IPv4HTTPSConnection(
            parsed.hostname, port, timeout=remaining_timeout(), context=ctx
        )
    else:
        conn = IPv4HTTPConnection(
            parsed.hostname, port, timeout=remaining_timeout()
        )

    try:
        conn.connect()
        if conn.sock is not None:
            conn.sock.settimeout(remaining_timeout())

        req_headers = {
            "Content-Type": "application/json; charset=utf-8",
            "Accept": "application/json",
            "Accept-Encoding": "identity",
            "Content-Length": str(len(payload_bytes)),
            "Connection": "close",
            **headers,
        }
        conn.request("POST", path, body=payload_bytes, headers=req_headers)

        if conn.sock is not None:
            conn.sock.settimeout(remaining_timeout())
        resp = conn.getresponse()

        chunks: list[bytes] = []
        while True:
            if conn.sock is not None:
                conn.sock.settimeout(remaining_timeout())
            chunk = resp.read(READ_CHUNK_BYTES)
            if not chunk:
                break
            chunks.append(chunk)

        resp_headers = {k.lower(): v for k, v in resp.getheaders()}
        return HTTPResponseData(
            status=resp.status,
            headers=resp_headers,
            body=b"".join(chunks),
        )
    finally:
        conn.close()


def _extract_error_snippet(body: bytes, status: int) -> str:
    text = body.decode("utf-8", errors="replace").strip()
    if not text:
        return f"HTTP {status} (empty body)"
    try:
        parsed = json.loads(text)
        if isinstance(parsed, dict) and "error" in parsed:
            err = parsed["error"]
            if isinstance(err, dict) and "message" in err:
                return f"HTTP {status}: {err['message']}"
            return f"HTTP {status}: {err}"
    except json.JSONDecodeError:
        pass
    compact = " ".join(text.split())
    return f"HTTP {status}: {compact[:300]}"


def _strip_optional_json_fence(raw_text: str) -> str:
    stripped = raw_text.strip()
    if stripped.startswith("```") and stripped.endswith("```"):
        lines = stripped.splitlines()
        if len(lines) >= 3 and lines[-1].strip() == "```":
            return "\n".join(lines[1:-1]).strip()
    return stripped


def parse_gemini_file_map(resp_body: bytes) -> dict[str, str]:
    try:
        envelope = json.loads(resp_body.decode("utf-8"))
    except (UnicodeDecodeError, json.JSONDecodeError) as exc:
        raise WorkerExecutionError(f"Router returned non-JSON response: {exc}") from exc

    if not isinstance(envelope, dict):
        raise WorkerExecutionError("Router response envelope is not a JSON object.")

    if "error" in envelope:
        raise WorkerExecutionError(f"Gemini API error payload: {envelope['error']}")

    candidates = envelope.get("candidates")
    if not isinstance(candidates, list) or not candidates:
        feedback = envelope.get("promptFeedback")
        raise WorkerExecutionError(
            f"Gemini response contained no candidates (promptFeedback={feedback})"
        )

    cand = candidates[0]
    if not isinstance(cand, dict):
        raise WorkerExecutionError("Invalid candidate structure in Gemini response.")

    finish_reason = cand.get("finishReason", "UNKNOWN")
    parts = cand.get("content", {}).get("parts", [])
    if not isinstance(parts, list) or not parts:
        raise WorkerExecutionError(
            f"Candidate contained no content parts (finishReason={finish_reason})"
        )

    # Skip internal reasoning parts (`{"thought": true, ...}`) emitted by thinking models
    text_chunks = [
        p["text"]
        for p in parts
        if isinstance(p, dict) and not p.get("thought") and isinstance(p.get("text"), str)
    ]
    raw_output = "".join(text_chunks).strip()
    if not raw_output:
        raise WorkerExecutionError(
            f"Model produced empty text output (finishReason={finish_reason})"
        )

    cleaned = _strip_optional_json_fence(raw_output)
    try:
        file_map = json.loads(cleaned)
    except json.JSONDecodeError as exc:
        snippet = " ".join(raw_output.split())[:240]
        raise WorkerExecutionError(
            f"Worker output is not valid JSON (finishReason={finish_reason}): {exc} | snippet: {snippet!r}"
        ) from exc

    if not isinstance(file_map, dict):
        raise WorkerExecutionError(
            f"Worker output must be a JSON object {{filepath: content}}, got {type(file_map).__name__}"
        )
    if not file_map:
        raise WorkerExecutionError("Worker returned an empty file map {}.")

    validated: dict[str, str] = {}
    for k, v in file_map.items():
        if not isinstance(k, str) or not k.strip():
            raise WorkerExecutionError(f"Invalid file path key in worker JSON: {k!r}")
        if not isinstance(v, str):
            raise WorkerExecutionError(
                f"Content for {k!r} must be a string, got {type(v).__name__}"
            )
        validated[k] = v

    return validated


def validate_and_write_worker_files(
    worker: WorkerSpec,
    file_map: dict[str, str],
) -> list[tuple[str, int]]:
    """Validate every path against worker's output_files whitelist before writing any file."""
    staged: list[tuple[AllowedOutput, str]] = []
    seen_targets: set[Path] = set()
    allowed_names = [o.declared for o in worker.output_files]

    for returned_path, content in file_map.items():
        if _has_dotdot(returned_path):
            raise WorkerExecutionError(
                f"Path traversal blocked in worker response key: {returned_path!r}"
            )

        norm_key = PurePosixPath(returned_path.replace("\\", "/")).as_posix()
        allowed = worker.output_lookup.get(returned_path) or worker.output_lookup.get(norm_key)
        if allowed is None:
            raise WorkerExecutionError(
                f"Unauthorized file in worker output: {returned_path!r} "
                f"(allowed output_files: {allowed_names})"
            )

        if allowed.target_path in seen_targets:
            raise WorkerExecutionError(
                f"Duplicate target file in worker output: {returned_path!r}"
            )
        seen_targets.add(allowed.target_path)

        _check_no_symlinks_in_chain(allowed.target_path, allowed.jail_root)
        if allowed.target_path.exists() and allowed.target_path.is_dir():
            raise WorkerExecutionError(
                f"Cannot overwrite directory with file: {allowed.target_path}"
            )
        staged.append((allowed, content))

    written: list[tuple[str, int]] = []
    for allowed, content in staged:
        parent = allowed.target_path.parent
        parent.mkdir(parents=True, exist_ok=True)
        _check_no_symlinks_in_chain(allowed.target_path, allowed.jail_root)
        if not parent.resolve().is_relative_to(allowed.jail_root.resolve()):
            raise WorkerExecutionError(
                f"Resolved parent {parent} escaped jail root {allowed.jail_root}"
            )

        data_bytes = content.encode("utf-8")
        existing_mode: int | None = None
        if allowed.target_path.exists():
            existing_mode = allowed.target_path.stat().st_mode & 0o777

        tmp_path: Path | None = None
        try:
            with tempfile.NamedTemporaryFile(
                mode="wb",
                dir=parent,
                prefix=f".swarm_{worker.id}_",
                suffix=".tmp",
                delete=False,
            ) as tmp_file:
                tmp_path = Path(tmp_file.name)
                tmp_file.write(data_bytes)
                tmp_file.flush()
            if existing_mode is not None:
                os.chmod(tmp_path, existing_mode)
            else:
                os.chmod(tmp_path, 0o666 & ~_PROCESS_UMASK)
            os.replace(tmp_path, allowed.target_path)
            tmp_path = None
        finally:
            if tmp_path is not None and tmp_path.exists():
                tmp_path.unlink(missing_ok=True)

        written.append((allowed.declared, len(data_bytes)))

    return written


def _compute_retry_delay(retry_num: int, headers: dict[str, str] | None = None) -> float:
    if headers and "retry-after" in headers:
        try:
            ra = float(headers["retry-after"].strip())
            if 0 < ra <= 30.0:
                return ra
        except ValueError:
            pass
    base = 2.0 * (2 ** retry_num)
    return base * (0.8 + random.random() * 0.4)


async def run_worker(
    worker: WorkerSpec,
    *,
    router_url: str,
    timeout_sec: float,
    max_retries: int,
    run_id: str,
    executor: ThreadPoolExecutor,
) -> WorkerResult:
    t0 = time.perf_counter()
    attempts = 0
    loop = asyncio.get_running_loop()

    try:
        user_prompt = build_worker_user_prompt(worker)
        request_payload = {
            "systemInstruction": {
                "parts": [{"text": WORKER_SYSTEM_INSTRUCTION}],
            },
            "contents": [
                {
                    "role": "user",
                    "parts": [{"text": user_prompt}],
                }
            ],
            "generationConfig": {
                "responseMimeType": "application/json",
            },
        }
        payload_bytes = json.dumps(request_payload, ensure_ascii=False).encode("utf-8")

        quoted_model = urllib.parse.quote(worker.model, safe=":-._")
        endpoint = f"{router_url.rstrip('/')}/v1beta/models/{quoted_model}:generateContent"
        headers = {
            "X-Agent-Id": f"swarm-{run_id}-{worker.id}",
        }

        print(f"[{worker.id}] START -> model={worker.model}", flush=True)

        resp: HTTPResponseData | None = None
        for retry_idx in range(max_retries + 1):
            attempts = retry_idx + 1
            try:
                resp = await loop.run_in_executor(
                    executor,
                    _post_json_ipv4_sync,
                    endpoint,
                    payload_bytes,
                    headers,
                    timeout_sec,
                )
            except TimeoutError as exc:
                if retry_idx < max_retries:
                    delay = _compute_retry_delay(retry_idx)
                    print(
                        f"[{worker.id}] RETRY {retry_idx + 1}/{max_retries} after timeout "
                        f"({exc}); sleeping {delay:.1f}s...",
                        flush=True,
                    )
                    await asyncio.sleep(delay)
                    continue
                raise WorkerExecutionError(
                    f"Timed out after {attempts} attempt(s) ({timeout_sec:.0f}s limit): {exc}"
                ) from exc
            except OSError as exc:
                raise WorkerExecutionError(
                    f"Network error connecting to {endpoint}: {exc}"
                ) from exc

            if resp.status in RETRYABLE_STATUSES:
                err_msg = _extract_error_snippet(resp.body, resp.status)
                if retry_idx < max_retries:
                    delay = _compute_retry_delay(retry_idx, resp.headers)
                    print(
                        f"[{worker.id}] RETRY {retry_idx + 1}/{max_retries} on HTTP {resp.status} "
                        f"({err_msg}); sleeping {delay:.1f}s...",
                        flush=True,
                    )
                    await asyncio.sleep(delay)
                    continue
                raise WorkerExecutionError(
                    f"Failed after {attempts} attempt(s): {err_msg}"
                )

            if resp.status < 200 or resp.status >= 300:
                raise WorkerExecutionError(_extract_error_snippet(resp.body, resp.status))

            break

        assert resp is not None
        file_map = parse_gemini_file_map(resp.body)
        written = await loop.run_in_executor(
            executor,
            validate_and_write_worker_files,
            worker,
            file_map,
        )
        elapsed = time.perf_counter() - t0
        files_str = ", ".join(name for name, _ in written)
        print(
            f"[{worker.id}] OK in {elapsed:.2f}s (attempts={attempts}) -> {files_str}",
            flush=True,
        )
        return WorkerResult(
            worker_id=worker.id,
            model=worker.model,
            ok=True,
            elapsed_sec=elapsed,
            attempts=attempts,
            written_files=written,
        )
    except WorkerExecutionError as exc:
        elapsed = time.perf_counter() - t0
        print(f"[{worker.id}] FAIL in {elapsed:.2f}s -> {exc}", flush=True)
        return WorkerResult(
            worker_id=worker.id,
            model=worker.model,
            ok=False,
            elapsed_sec=elapsed,
            attempts=max(1, attempts),
            error=str(exc),
        )
    except Exception as exc:  # Unexpected safeguard so one worker never crashes gather()
        elapsed = time.perf_counter() - t0
        msg = f"Unexpected {type(exc).__name__}: {exc}"
        print(f"[{worker.id}] FAIL in {elapsed:.2f}s -> {msg}", flush=True)
        return WorkerResult(
            worker_id=worker.id,
            model=worker.model,
            ok=False,
            elapsed_sec=elapsed,
            attempts=max(1, attempts),
            error=msg,
        )


def print_summary(results: list[WorkerResult], wall_elapsed: float) -> None:
    line = "=" * 78
    print(f"\n{line}")
    print("SWARM EXECUTION SUMMARY")
    print(line)

    ok_count = 0
    total_files = 0

    for res in results:
        status = "OK" if res.ok else "FAIL"
        if res.ok:
            ok_count += 1
        total_files += len(res.written_files)

        print(
            f"[{status:4}] {res.worker_id} "
            f"(model={res.model}, time={res.elapsed_sec:.2f}s, attempts={res.attempts})"
        )
        if res.written_files:
            for path_str, size_bytes in res.written_files:
                print(f"       + wrote: {path_str} ({size_bytes} bytes)")
        else:
            print("       + wrote: (none)")
        if res.error:
            print(f"       ! error: {res.error}")

    fail_count = len(results) - ok_count
    print("-" * 78)
    print(
        f"TOTAL: {ok_count}/{len(results)} OK, {fail_count} FAIL | "
        f"Files written: {total_files} | Wall time: {wall_elapsed:.2f}s"
    )
    print(line, flush=True)


async def execute_swarm(
    workers: list[WorkerSpec],
    *,
    router_url: str,
    timeout_sec: float,
    max_retries: int,
) -> list[WorkerResult]:
    run_id = uuid.uuid4().hex[:8]
    max_threads = max(8, len(workers))
    with ThreadPoolExecutor(max_workers=max_threads, thread_name_prefix="swarm") as executor:
        coros = [
            run_worker(
                w,
                router_url=router_url,
                timeout_sec=timeout_sec,
                max_retries=max_retries,
                run_id=run_id,
                executor=executor,
            )
            for w in workers
        ]
        return list(await asyncio.gather(*coros))


def build_arg_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(
        description="Lightweight parallel multi-agent orchestrator for local gemini-router."
    )
    parser.add_argument(
        "plan",
        type=Path,
        help="Path to JSON plan file (e.g., tasks.json).",
    )
    parser.add_argument(
        "-C",
        "--workdir",
        type=Path,
        default=None,
        help="Base working directory for relative context_files and output_files (default: CWD).",
    )
    parser.add_argument(
        "--router-url",
        default=os.environ.get("GEMINI_ROUTER_URL", DEFAULT_ROUTER_URL),
        help=f"Base URL of local gemini-router (default: {DEFAULT_ROUTER_URL}).",
    )
    parser.add_argument(
        "--default-model",
        default=DEFAULT_MODEL,
        help=f"Default model when omitted in worker spec (default: {DEFAULT_MODEL}).",
    )
    parser.add_argument(
        "--timeout",
        type=float,
        default=DEFAULT_TIMEOUT_SEC,
        help=f"Per-attempt HTTP timeout in seconds (default: {DEFAULT_TIMEOUT_SEC:g}).",
    )
    parser.add_argument(
        "--retries",
        type=int,
        default=DEFAULT_MAX_RETRIES,
        help=f"Max retries on HTTP 429/503 or timeout (default: {DEFAULT_MAX_RETRIES}).",
    )
    parser.add_argument(
        "--dry-run",
        action="store_true",
        help="Validate tasks.json and check conflicts without sending requests or writing files.",
    )
    return parser


def main(argv: list[str] | None = None) -> int:
    parser = build_arg_parser()
    args = parser.parse_args(argv)

    if args.timeout <= 0:
        print("ERROR: --timeout must be > 0", file=sys.stderr)
        return 2
    if args.retries < 0:
        print("ERROR: --retries must be >= 0", file=sys.stderr)
        return 2

    try:
        workdir, workers = load_and_validate_plan(
            plan_path=args.plan,
            cli_workdir=args.workdir,
            default_model=args.default_model,
        )
    except PlanValidationError as exc:
        print(f"PRE-FLIGHT ERROR: {exc}", file=sys.stderr)
        return 1

    total_outputs = sum(len(w.output_files) for w in workers)
    print(
        f"Swarm pre-flight OK: {len(workers)} worker(s), {total_outputs} target file(s), "
        f"0 conflicts | workdir={workdir} | router={args.router_url}",
        flush=True,
    )

    if args.dry_run:
        for w in workers:
            outs = ", ".join(o.declared for o in w.output_files)
            ctxs = ", ".join(c.declared for c in w.context_files) or "(none)"
            print(f"  - [{w.id}] model={w.model} | context=[{ctxs}] | outputs=[{outs}]")
        return 0

    wall_t0 = time.perf_counter()
    results = asyncio.run(
        execute_swarm(
            workers,
            router_url=args.router_url,
            timeout_sec=args.timeout,
            max_retries=args.retries,
        )
    )
    wall_elapsed = time.perf_counter() - wall_t0
    print_summary(results, wall_elapsed)

    return 0 if all(r.ok for r in results) else 1


if __name__ == "__main__":
    raise SystemExit(main())
