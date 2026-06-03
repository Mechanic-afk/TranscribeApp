import logging
import sys

from services.separation_service import SeparationService

logging.basicConfig(level=logging.INFO, format="%(asctime)s [%(levelname)s] %(message)s")

if len(sys.argv) != 3:
    print("Usage: python test_separation.py <input_audio> <output_vocals.wav>")
    sys.exit(1)

input_path, output_path = sys.argv[1], sys.argv[2]

print("Loading Demucs...")
service = SeparationService()
print(f"Extracting vocals: {input_path} -> {output_path}")
service.extract_vocals(input_path, output_path)
print("Done.")