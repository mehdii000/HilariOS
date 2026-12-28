# absolute time of every frame, from the notes Android's recorder leaves at the end of the file
import struct,sys
def stamps(p):
    b=open(p,'rb').read(); i=b.rfind(b'#VV1NSC0PET1ME2#')
    if i<0: raise SystemExit('no time notes in '+p)
    c=struct.unpack('<I',b[i+28:i+32])[0]; return list(struct.unpack('<%dQ'%c,b[i+32:i+32+8*c]))
if __name__=='__main__':
    s=stamps(sys.argv[1]); print(len(s),s[0],(s[-1]-s[0])/1e9)
