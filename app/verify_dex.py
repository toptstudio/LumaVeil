#!/usr/bin/env python3
"""Validate DEX structure and integrity before APK packaging."""

import argparse
import hashlib
import struct
import sys
import zlib
from pathlib import Path

HEADER_SIZE = 0x70
STANDARD_ENDIAN_TAG = 0x12345678


def verify_dex(path: Path) -> int:
    data = path.read_bytes()
    if len(data) < HEADER_SIZE:
        raise ValueError("file is shorter than a DEX header")

    magic = data[:8]
    if magic[:4] != b"dex\n" or magic[7] != 0 or not magic[4:7].isdigit():
        raise ValueError("invalid DEX magic/version")

    file_size, header_size, endian_tag = struct.unpack_from("<III", data, 32)
    if file_size != len(data):
        raise ValueError(f"header file_size={file_size}, actual={len(data)}")
    if header_size != HEADER_SIZE:
        raise ValueError(f"header_size={header_size}, expected={HEADER_SIZE}")
    if endian_tag != STANDARD_ENDIAN_TAG:
        raise ValueError(f"unsupported endian tag 0x{endian_tag:08x}")
    if file_size % 4 != 0:
        raise ValueError("DEX file size is not four-byte aligned")

    link_size, link_off = struct.unpack_from("<II", data, 44)
    if (link_size == 0) != (link_off == 0):
        raise ValueError("link_size/link_off pair is inconsistent")
    if link_size and link_off + link_size > file_size:
        raise ValueError("link section extends beyond the DEX file")

    map_off = struct.unpack_from("<I", data, 52)[0]
    if map_off < HEADER_SIZE or map_off >= file_size or map_off % 4:
        raise ValueError("map_off is outside the DEX file or not aligned")

    data_size, data_off = struct.unpack_from("<II", data, 104)
    if data_size == 0 or data_off < HEADER_SIZE or data_off + data_size != file_size:
        raise ValueError("data section size/offset is inconsistent")
    if map_off < data_off or map_off >= file_size:
        raise ValueError("map_off is outside the data section")

    expected_signature = hashlib.sha1(data[32:]).digest()
    if data[12:32] != expected_signature:
        raise ValueError("DEX SHA-1 signature mismatch")

    expected_checksum = zlib.adler32(data[12:]) & 0xFFFFFFFF
    actual_checksum = struct.unpack_from("<I", data, 8)[0]
    if actual_checksum != expected_checksum:
        raise ValueError(
            f"DEX Adler-32 mismatch: stored=0x{actual_checksum:08x}, "
            f"computed=0x{expected_checksum:08x}"
        )

    return len(data)


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("dex_files", nargs="*", type=Path)
    args = parser.parse_args()

    if not args.dex_files:
        parser.error("pass one or more DEX files to verify")

    total = 0
    try:
        for path in args.dex_files:
            size = verify_dex(path)
            total += size
            print(f"DEX integrity OK: {path.name} ({size} bytes)")
    except (OSError, ValueError, struct.error) as error:
        print(f"DEX integrity FAILED: {error}", file=sys.stderr)
        return 1

    print(f"Verified {len(args.dex_files)} DEX file(s), {total} bytes total.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
