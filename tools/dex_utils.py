import hashlib
import re
import struct
import zlib


NAMES = (
    b'DgrControlsToggle',
    b'DgrLoadingOverlay',
    b'DgrUpdateChecker',
    b'DrunkenGoddessBootstrap',
)
PATTERN = re.compile(b'Lcom/winlator/cmod/(?:' + b'|'.join(NAMES) + rb')(?:\$[^;]+)?;')


def uleb(data, pos):
    value = 0
    for shift in range(0, 35, 7):
        byte = data[pos]
        pos += 1
        value |= (byte & 127) << shift
        if byte < 128:
            return value, pos
    raise ValueError('Некорректный ULEB128')


def string(data, pos):
    _, off = uleb(data, pos)
    return bytes(data[off:data.index(b'\0', off)])


class Dex:
    def __init__(self, data):
        assert data[:8] == b'dex\n039\0'
        assert struct.unpack_from('<I', data, 32)[0] == len(data)
        assert hashlib.sha1(data[32:]).digest() == data[12:32]
        assert zlib.adler32(data[12:]) == struct.unpack_from('<I', data, 8)[0]
        self.data = data
        self.strings = [string(data, off) for off, in self.table(56, '<I')]
        self.types = [self.strings[idx] for idx, in self.table(64, '<I')]
        self.rows = {self.types[row[0]]: row for row in self.table(96, '<8I')}
        self.targets = {name for name in self.rows if PATTERN.fullmatch(name)}
        self.protos = [(self.type_list(args), self.types[r]) for _, r, args in self.table(72, '<III')]
        self.fields = [(self.types[c], self.strings[n], self.types[t]) for c, t, n in self.table(80, '<HHI')]
        self.methods = [(self.types[c], self.strings[n], self.protos[p]) for c, p, n in self.table(88, '<HHI')]

    def table(self, location, fmt):
        count, start = struct.unpack_from('<II', self.data, location)
        size = count * struct.calcsize(fmt)
        return struct.iter_unpack(fmt, self.data[start:start + size])

    def type_list(self, offset):
        if offset == 0:
            return ()
        size = struct.unpack_from('<I', self.data, offset)[0]
        indices = struct.unpack_from(f'<{size}H', self.data, offset + 4)
        return tuple(self.types[index] for index in indices)

    def signature(self, name):
        _, flags, parent, interfaces, _, _, offset, _ = self.rows[name]
        base = None
        if parent != 0xffffffff:
            base = self.types[parent]
        members = {}
        if offset:
            sizes = []
            for _ in range(4):
                count, offset = uleb(self.data, offset)
                sizes.append(count)
            for category, size in enumerate(sizes):
                idx = 0
                for _ in range(size):
                    delta, offset = uleb(self.data, offset)
                    idx += delta
                    access, offset = uleb(self.data, offset)
                    if category < 2:
                        key = self.fields[idx]
                    else:
                        code, offset = uleb(self.data, offset)
                        key = self.methods[idx]
                        assert bool(code) == (access & 0x500 == 0)
                    assert key[0] == name
                    members[key] = (category, access)
        return (flags, base, self.type_list(interfaces)), members

    def strip(self):
        # Удаляем определения классов из входной таблицы. D8 заново запишет все используемые секции.
        buf = bytearray(self.data)
        count, start = struct.unpack_from('<II', buf, 96)
        assert count == len(self.rows)
        assert {k.split(b'$')[0].removesuffix(b';').split(b'/')[-1] for k in self.targets} == set(NAMES)
        rows = [struct.pack('<8I', *row) for name, row in self.rows.items() if name not in self.targets]
        buf[start:start + count * 32] = b''.join(rows).ljust(count * 32, b'\0')
        struct.pack_into('<I', buf, 96, len(rows))
        mp = struct.unpack_from('<I', buf, 52)[0]
        for i in range(struct.unpack_from('<I', buf, mp)[0]):
            entry = mp + 4 + 12 * i
            kind, n, offset = struct.unpack_from('<HxxII', buf, entry)
            if kind == 6:
                assert n == count and offset == start
                struct.pack_into('<I', buf, entry + 4, len(rows))
                break
        else:
            raise ValueError('Нет таблицы классов')
        buf[12:32] = hashlib.sha1(buf[32:]).digest()
        struct.pack_into('<I', buf, 8, zlib.adler32(buf[12:]))
        return buf
