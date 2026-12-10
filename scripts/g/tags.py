import sys
b = open(sys.argv[1], 'rb').read()
end = b.find(b'HDNS')
def tag(t):
    i = b.find(t, 12, end)
    return b[i:b.index(b'\0', i)].decode() if i > 0 else ''
print(tag(b'FLAG'), tag(b'TC'), tag(b'!V'))
