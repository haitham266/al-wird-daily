import onnxruntime as ort, numpy as np, glob, sys, json, subprocess
s=ort.InferenceSession('m/model.int8.onnx')
print('IN',[(i.name,i.shape,i.type) for i in s.get_inputs()]); print('OUT',[(i.name,i.shape,i.type) for i in s.get_outputs()])
print('META',s.get_modelmeta().custom_metadata_map)
print('TOK',open('m/tokens.txt').read().replace('\n','|'))
sp=json.load(open('m/spelling.json'));print('SPELL',len(sp),list(sp.items())[:40] if isinstance(sp,dict) else sp[:40])
import sherpa_onnx, time
r=sherpa_onnx.OfflineRecognizer.from_zipformer_ctc(model='m/model.int8.onnx',tokens='m/tokens.txt',num_threads=1)
def load(f,speed=1.0):
    af=['-af',f'atempo={speed}'] if speed!=1 else []
    b=subprocess.run(['ffmpeg','-v','error','-i',f,*af,'-ar','16000','-ac','1','-f','f32le','-'],capture_output=True).stdout
    return np.frombuffer(b,np.float32)
def dec(w):
    st=r.create_stream(); st.accept_waveform(16000,w); r.decode_stream(st); return st.result.text
t=time.time();tot=0
for f in sorted(glob.glob('lib/audio/tasbih/*.mp3'))+sorted(glob.glob('lib/audio/phrases/*.mp3')):
    w=load(f); tot+=len(w)/16000
    print(f.split('/')[-1],'|',dec(w),'| x1.5:',dec(load(f,1.5)),'| x2:',dec(load(f,2)))
print('RTF',(time.time()-t)/tot/2.2)
for f in sorted(glob.glob('lib/audio/hadith/*.mp3'))[:3]: print('NEG',dec(load(f)[:16000*15]))
for i in range(1,40):
    try: print('HUMAN',i,dec(load(f'human/audio/{i}.mp3')[:16000*15]))
    except Exception as e: print(i,e)
