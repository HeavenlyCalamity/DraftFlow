# DraftFlow

End-to-end multi-agent AI research, RAG, storyboard, 1080p video synthesis, and multi-platform export pipeline built for **100% free-tier cloud deployment**.

## Cloud Architecture

| Layer | Service | Role |
| :--- | :--- | :--- |
| **Frontend** | **Vercel** (`frontend/`) | LeetCode-style split-pane studio (Google Sans, Light & Dark modes) |
| **Backend** | **Render** (`backend/`, Docker, Java 21 + Spring AI) | Multi-agent orchestration, RAG queries, REST/SSE API, worker pull-queue |
| **Database & Storage** | **Supabase** (Postgres + `pgvector` + S3 Storage) | Pipeline state, HNSW vector memory, presigned MP4/thumbnail storage |
| **GPU Video Worker** | **Kaggle** (`worker-kaggle/kaggle_worker.ipynb`) | Pulls jobs over HTTPS, generates scene keyframes, animates them with NVIDIA Cosmos image-to-video, adds TTS + Whisper captions, and renders a 1080p MP4 |

---

## Deployment Guide

### 1. Supabase (Database + `pgvector` + Storage)
1. Create a Supabase project.
2. Under **Storage**, create a bucket named `draftflow-media` and generate **S3 Access Keys** under *Project Settings -> Storage*.
3. Copy your Postgres connection string (`jdbc:postgresql://<host>:<port>/postgres?prepareThreshold=0`).

### 2. Render (Java 21 Spring AI Backend)
1. Connect `https://github.com/HeavenlyCalamity/DraftFlow` as a Blueprint (`render.yaml`) or Docker Web Service (`backend/Dockerfile`).
2. Set environment variables:
   - `SPRING_PROFILES_ACTIVE=cloud`
   - `DATABASE_URL`, `DATABASE_USERNAME`, `DATABASE_PASSWORD`
   - `S3_ENDPOINT`, `S3_REGION`, `S3_BUCKET`, `S3_ACCESS_KEY`, `S3_SECRET_KEY`
   - `GEMINI_API_KEY` (Google AI Studio key for Search Grounding & Critic/Research)
   - `NVIDIA_API_KEY` (NVIDIA API key for LLM/image generation and Cosmos image-to-video animation)
   - `WORKER_SHARED_SECRET` (random secret shared with Kaggle)
   - `CORS_ALLOWED_ORIGINS` (your Vercel URL, e.g. `https://draftflow.vercel.app`)

### 3. Vercel (Frontend)
1. Import the GitHub repository in Vercel and set **Root Directory** to `frontend`.
2. Add environment variable `VITE_API_BASE_URL` pointing to your Render URL (you can also update it live in the top-right settings popover).

### 4. Kaggle (GPU Pull-Worker)
1. Open `worker-kaggle/kaggle_worker.ipynb` on Kaggle with **GPU T4/P100** and **Internet** enabled.
2. Add Kaggle Secrets: `DRAFTFLOW_API_URL`, `WORKER_SHARED_SECRET`, and `NVIDIA_API_KEY`. The NVIDIA key enables image-to-video generation for every scene. Set `VIDEO_BACKEND=kenburns` only if you want the legacy still-image camera-motion fallback.
3. Run all cells to start polling Render and rendering 1080p MP4s.

---

## Local Trial Setup (Optional)

```bash
cp .env.example .env
docker compose up -d
mvn -f backend/pom.xml spring-boot:run -pl draftflow-app -Dspring-boot.run.profiles=local
```
