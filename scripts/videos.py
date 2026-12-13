"""Descarga los últimos vídeos de cada canal de YouTube de channels.json y los guarda en videos.json."""
import json, re, urllib.request, xml.etree.ElementTree as ET, datetime
NS = {'a': 'http://www.w3.org/2005/Atom', 'yt': 'http://www.youtube.com/xml/schemas/2015', 'm': 'http://search.yahoo.com/mrss/'}
chans = [c for c in json.load(open('channels.json', encoding='utf-8'))['channels'] if re.fullmatch(r'UC[\w-]{22}', c.get('yt', ''))]
out, fails = [], []
for c in chans:
    try:
        req = urllib.request.Request('https://www.youtube.com/feeds/videos.xml?channel_id=' + c['yt'], headers={'User-Agent': 'Mozilla/5.0'})
        root = ET.fromstring(urllib.request.urlopen(req, timeout=20).read())
        for e in root.findall('a:entry', NS)[:15]:
            link = e.find('a:link', NS).get('href', '')
            g = e.find('m:group', NS)
            st = g.find('m:community/m:statistics', NS) if g is not None else None
            out.append({'id': e.find('yt:videoId', NS).text, 't': e.find('a:title', NS).text, 'at': e.find('a:published', NS).text,
                        'ch': c['yt'], 'n': c['n'], 'sh': '/shorts/' in link,
                        'vw': int(st.get('views', 0)) if st is not None else 0,
                        'tx': ((g.find('m:description', NS).text or '') if g is not None else '')[:1500]})
    except Exception as ex:
        fails.append(f"{c['n']}: {ex}")
out.sort(key=lambda v: v['at'], reverse=True)
json.dump({'updated': datetime.datetime.now(datetime.timezone.utc).isoformat(timespec='seconds'), 'fails': fails, 'videos': out},
          open('videos.json', 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print(len(out), 'vídeos;', len(fails), 'fallos', fails)
