import express from 'express';
import cors from 'cors';
import multer from 'multer';

const app = express();
const port = Number(process.env.PORT || 10000);
const apiKey = process.env.GROQ_API_KEY;
const chatModel = process.env.GROQ_MODEL || 'openai/gpt-oss-120b';
const sttModel = process.env.GROQ_STT_MODEL || 'whisper-large-v3-turbo';
const upload = multer({ storage: multer.memoryStorage(), limits: { fileSize: 20 * 1024 * 1024 } });
app.use(cors());
app.use(express.json({ limit: '1mb' }));

app.get('/', (_req, res) => res.json({ name: 'FIKO API', status: 'ok', endpoints: ['/health', '/api/chat', '/api/transcribe'] }));
app.get('/health', (_req, res) => res.json({ ok: true, service: 'fiko-api', chatModel, sttModel, groqConfigured: Boolean(apiKey) }));

app.post('/api/chat', async (req, res) => {
  try {
    if (!apiKey) return res.status(503).json({ error: 'GROQ_API_KEY Render Environment bölməsində təyin edilməyib.' });
    const incoming = Array.isArray(req.body?.messages) ? req.body.messages : [];
    const messages = [
      { role: 'system', content: 'Sənin adın FİKO-dur. Səmimi, ağıllı, təbii və qısa danış. İstifadəçi Azərbaycan dilində danışırsa Azərbaycan dilində, Türkiyə türkcəsində danışırsa Türkiyə türkcəsində cavab ver. Dilini istifadəçinin mesajından müəyyən et. Səsli köməkçi kimi danış, lazımsız markdown istifadə etmə. İstifadəçi “özünü bağla”, “özünü söndür”, “söhbəti bitir”, “kendini kapat” və ya “konuşmayı bitir” deyirsə, nəzakətlə söhbətin bitdiyini bildir.' },
      ...incoming.filter(m => ['user','assistant'].includes(m?.role) && typeof m?.content === 'string').slice(-20)
    ];
    if (!messages.some(m => m.role === 'user')) return res.status(400).json({ error: 'Mesaj boş ola bilməz.' });
    const upstream = await fetch('https://api.groq.com/openai/v1/chat/completions', {
      method: 'POST', headers: { Authorization: `Bearer ${apiKey}`, 'Content-Type': 'application/json' },
      body: JSON.stringify({ model: chatModel, messages, temperature: 0.7, max_tokens: 700 })
    });
    const data = await upstream.json();
    if (!upstream.ok) return res.status(upstream.status).json({ error: data?.error?.message || 'Groq chat sorğusu uğursuz oldu.' });
    const reply = data?.choices?.[0]?.message?.content?.trim();
    if (!reply) return res.status(502).json({ error: 'Groq boş cavab qaytardı.' });
    res.json({ reply, model: chatModel });
  } catch (err) { console.error('chat:', err); res.status(500).json({ error: 'Server daxili xətası.' }); }
});

app.post('/api/transcribe', upload.single('file'), async (req, res) => {
  try {
    if (!apiKey) return res.status(503).json({ error: 'GROQ_API_KEY Render Environment bölməsində təyin edilməyib.' });
    if (!req.file) return res.status(400).json({ error: 'Audio faylı göndərilməyib.' });
    const form = new FormData();
    const blob = new Blob([req.file.buffer], { type: req.file.mimetype || 'audio/mp4' });
    form.append('file', blob, req.file.originalname || 'fiko-audio.m4a');
    form.append('model', sttModel);
    form.append('response_format', 'json');
    const upstream = await fetch('https://api.groq.com/openai/v1/audio/transcriptions', { method: 'POST', headers: { Authorization: `Bearer ${apiKey}` }, body: form });
    const data = await upstream.json();
    if (!upstream.ok) return res.status(upstream.status).json({ error: data?.error?.message || 'Groq transcription sorğusu uğursuz oldu.' });
    res.json({ text: data.text || '' });
  } catch (err) { console.error('transcribe:', err); res.status(500).json({ error: 'Səs emalı zamanı server xətası.' }); }
});

app.listen(port, '0.0.0.0', () => console.log(`FIKO API listening on ${port}; model=${chatModel}; stt=${sttModel}`));
