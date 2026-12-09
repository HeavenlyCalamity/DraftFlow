# DraftFlow

End-to-end multi-agent AI research, RAG, storyboard, 1080p video synthesis, and multi-platform export pipeline built for **100% free-tier cloud deployment**.

## Cloud Architecture

| Layer | Service | Role |
| :--- | :--- | :--- |
| **Frontend** | **Vercel** (`frontend/`) | LeetCode-style split-pane studio (Google Sans, Light & Dark modes) |
| **Backend** | **Render** (`backend/`, Docker, Java 21 + Spring AI) | Multi-agent orchestration, RAG queries, REST/SSE API, worker pull-queue |
| **Database & Storage** | **Supabase** (Postgres + `pgvector` + S3 Storage) | Pipeline state, HNSW vector memory, presigned MP4/thumbnail storage |
| **Video Worker** | **Google Cloud VM** or **Kaggle** (`worker-kaggle/`) | Pulls jobs over HTTPS, generates stylized anime clips with Vertex AI Veo or draws local cartoons, adds Hindi TTS + Whisper captions, and renders a 30-fps MP4 |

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
   - `NVIDIA_API_KEY` (NVIDIA API key for LLM and image generation)
   - `WORKER_SHARED_SECRET` (random secret shared with Kaggle)
   - `CORS_ALLOWED_ORIGINS` (your Vercel URL, e.g. `https://draftflow.vercel.app`)

### 3. Vercel (Frontend)
1. Import the GitHub repository in Vercel and set **Root Directory** to `frontend`.
2. Add environment variable `VITE_API_BASE_URL` pointing to your Render URL (you can also update it live in the top-right settings popover).

### 4. Kaggle (GPU Pull-Worker)
1. Open `worker-kaggle/kaggle_worker.ipynb` on Kaggle with **GPU T4/P100** and **Internet** enabled.
2. Add Kaggle Secrets: `DRAFTFLOW_API_URL` and `WORKER_SHARED_SECRET`. Kaggle uses Edge TTS by default; the storyboard editor offers `hi-IN-SwaraNeural` and `hi-IN-MadhurNeural`.
3. Run all cells to start polling Render.

### 5. Google Cloud Vertex AI video generation
1. On the Google Cloud project used by the worker VM, enable the **Vertex AI API** and make sure billing is active.
2. Grant the VM's service account **Vertex AI User** on the project and **Storage Object User** on a Cloud Storage bucket used for temporary Veo outputs.
3. Set these worker environment variables in `/etc/draftflow-worker.env`:
   - `VIDEO_BACKEND=vertex-veo`
   - `GOOGLE_CLOUD_PROJECT` (project ID)
   - `GOOGLE_CLOUD_LOCATION=us-central1`
   - `GOOGLE_CLOUD_STORAGE_BUCKET` (bucket name only, without `gs://`)
   - `GOOGLE_VIDEO_MODEL=veo-3.1-fast-generate-001` (720p, lower-cost Veo variant)
   - `TTS_BACKEND=google-cloud`
   - `GOOGLE_TTS_VOICE=hi-IN-Chirp3-HD-Achernar`
4. Enable the **Cloud Text-to-Speech API**. In the worker virtual environment, install the packages from `worker-kaggle/requirements.txt`, then restart `draftflow-worker`. Veo video generation and Chirp HD speech synthesis are billed; check current pricing and configure a budget alert before rendering.

---

## Local Trial Setup (Optional)

```bash
cp .env.example .env
docker compose up -d
mvn -f backend/pom.xml spring-boot:run -pl draftflow-app -Dspring-boot.run.profiles=local
```
