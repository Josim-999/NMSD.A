"""Hearing and speaking. Every model runs on this computer, so both are free."""
import asyncio
from concurrent.futures import ThreadPoolExecutor

import numpy as np
import soxr

from . import config

RATE = 16000  # rate used inside the app
_RELEASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download"
STT_DIR = "sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8"
VOICES = {
    "jenny": "vits-piper-en_GB-jenny_dioco-medium",
    "amy": "vits-piper-en_US-amy-medium",
    "kokoro": "kokoro-int8-multi-lang-v1_0",
}
KOKORO_SPEAKER = 3  # af_heart, a US female voice


def model_urls(voice=None):
    """{path under models/: download URL} of what the chosen voice needs."""
    name = VOICES.get(voice or config.VOICE)
    if not name:
        raise SystemExit(f"VOICE must be one of: {', '.join(VOICES)}")
    return {
        "silero_vad.onnx": f"{_RELEASE}/asr-models/silero_vad.onnx",
        STT_DIR: f"{_RELEASE}/asr-models/{STT_DIR}.tar.bz2",
        name: f"{_RELEASE}/tts-models/{name}.tar.bz2",
    }


class SpeechEngine:
    """One set of loaded models. Work is queued on one thread per direction."""

    def __init__(self):
        import sherpa_onnx as so

        self._so = so
        m = config.MODELS_DIR
        d = m / STT_DIR
        self._stt = so.OfflineRecognizer.from_transducer(
            encoder=str(d / "encoder.int8.onnx"), decoder=str(d / "decoder.int8.onnx"),
            joiner=str(d / "joiner.int8.onnx"), tokens=str(d / "tokens.txt"),
            model_type="nemo_transducer", num_threads=4)
        v = m / VOICES[config.VOICE]
        if config.VOICE == "kokoro":
            model = so.OfflineTtsModelConfig(num_threads=4, kokoro=so.OfflineTtsKokoroModelConfig(
                model=str(v / "model.int8.onnx"), voices=str(v / "voices.bin"),
                tokens=str(v / "tokens.txt"), data_dir=str(v / "espeak-ng-data"),
                dict_dir=str(v / "dict"), lexicon=str(v / "lexicon-us-en.txt")))
        else:
            model = so.OfflineTtsModelConfig(num_threads=4, vits=so.OfflineTtsVitsModelConfig(
                model=str(next(v.glob("*.onnx"))), tokens=str(v / "tokens.txt"),
                data_dir=str(v / "espeak-ng-data")))
        self._tts = so.OfflineTts(so.OfflineTtsConfig(model=model))
        self._stt_pool = ThreadPoolExecutor(1)
        self._tts_pool = ThreadPoolExecutor(1)

    def new_vad(self):
        c = self._so.VadModelConfig()
        c.silero_vad.model = str(config.MODELS_DIR / "silero_vad.onnx")
        c.silero_vad.threshold = 0.5
        c.silero_vad.min_speech_duration = 0.2
        c.silero_vad.min_silence_duration = 0.55  # a pause this long ends their turn
        c.silero_vad.max_speech_duration = 20
        c.sample_rate = RATE
        return self._so.VoiceActivityDetector(c, buffer_size_in_seconds=60)

    def _transcribe(self, x):
        s = self._stt.create_stream()
        s.accept_waveform(RATE, x)
        self._stt.decode_stream(s)
        return s.result.text.strip()

    def _speak(self, text):
        sid = KOKORO_SPEAKER if config.VOICE == "kokoro" else 0
        a = self._tts.generate(text, sid=sid, speed=config.VOICE_SPEED)
        if not a.samples:
            return np.zeros(0, dtype=np.float32)
        return soxr.resample(np.asarray(a.samples, dtype=np.float32), a.sample_rate, RATE)

    async def transcribe(self, x):
        return await asyncio.get_running_loop().run_in_executor(self._stt_pool, self._transcribe, x)

    async def speak(self, text):
        return await asyncio.get_running_loop().run_in_executor(self._tts_pool, self._speak, text)
