"""Regenerate compact glyph features locally. No customer images are inputs."""
from PIL import Image, ImageFont, ImageDraw
from pathlib import Path
import struct
letters='0123456789本单收入行驶里程全预估金额司机总劳动报酬元公更多操作价格详情收费明细'
with open('app/src/main/assets/fare.dat','wb') as out:
    for path in [*Path('/usr/share/fonts/opentype/noto').glob('NotoSansCJK-*.ttc'),*Path('/usr/share/fonts/truetype/noto').glob('NotoSans-*.ttf')]:
        if 'Italic' in path.name or 'Thin' in path.name:continue
        font=ImageFont.truetype(str(path),54,index=2 if path.suffix=='.ttc' else 0)
        for ch in letters if path.suffix=='.ttc' else letters[:10]:
            im=Image.new('L',(96,96))
            ImageDraw.Draw(im).text((10,4),ch,255,font=font)
            im=im.crop(im.getbbox()).resize((16,16),Image.Resampling.BOX)
            out.write(struct.pack('>H',ord(ch))+im.tobytes())
