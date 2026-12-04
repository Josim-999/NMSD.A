# Tomorrow, Together: 10-minute version

Made with free, open-source tools only (no accounts, no credits):

- **Visuals:** drawn and animated in Python (Pillow + NumPy), 30 shots, 1280x720 @ 24 fps
- **Narration:** [Kokoro TTS](https://github.com/thewh1teagle/kokoro-onnx) (Apache-2.0), voice `af_heart`
- **Music:** synthesised in NumPy (original, no licence needed)
- **Edit and encode:** FFmpeg

Rebuild (needs `pip install kokoro-onnx soundfile pillow numpy` and the two Kokoro model files from the
kokoro-onnx GitHub release in this folder as `k.onnx` and `voices.bin`):

```bash
python3 tts10.py                              # narration -> vo_XX.wav, vo_dur.json
seq 0 29 | xargs -P 4 -I{} python3 film10.py {}   # render shots
python3 mix10.py                              # music, mix, crossfades -> Tomorrow-Together-10min.mp4
```
