"""Backend package initialization before native numerical libraries are loaded."""
import os
import sys

# Anaconda MKL and the PyTorch/OpenCV OpenMP runtimes can otherwise abort the
# Windows process during reconstruction. Respect explicitly configured runtimes.
if sys.platform == 'win32':
    os.environ.setdefault('MKL_THREADING_LAYER', 'SEQUENTIAL')
