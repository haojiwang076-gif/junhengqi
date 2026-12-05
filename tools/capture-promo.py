from pathlib import Path
import re
import subprocess as sp
import time
import xml.etree.ElementTree as ET

out = Path('captures')
out.mkdir(exist_ok=True)
app = 'com.asmr.player.asmreq'

def adb(*args, timeout=40):
    return sp.check_output(['adb',*args], timeout=timeout)

def sh(cmd):
    return adb('shell', cmd).decode(errors='replace')

def shot(name):
    (out/(name+'.png')).write_bytes(adb('exec-out','screencap','-p'))

def dump():
    sh('uiautomator dump /sdcard/window.xml')
    data = adb('exec-out','cat','/sdcard/window.xml')
    (out/'last-window.xml').write_bytes(data)
    return ET.fromstring(data)

def tap(*names, partial=False, required=True):
    for attempt in range(5 if required else 1):
        root = dump()
        for dialog in root.iter('node'):
            if dialog.get('text') not in ('Close app', '关闭应用'):
                continue
            if dialog.get('package') != 'android':
                continue
            l,t,r,b = map(int, re.findall(r'\d+', dialog.get('bounds')))
            sh(f'input tap {(l+r)//2} {(t+b)//2}')
            time.sleep(1.5)
            root = dump()
            break
        for n in root.iter('node'):
            vals = (n.get('text',''),n.get('content-desc',''))
            match = any(name in val if partial else name == val for name in names for val in vals)
            if match:
                l,t,r,b = map(int,re.findall(r'\d+',n.get('bounds')))
                sh(f'input tap {(l+r)//2} {(t+b)//2}')
                time.sleep(1.2)
                print('Opened',vals,flush=True)
                return True
        time.sleep(2)
    if required:
        raise RuntimeError(f'Could not find {names}')

def ready_shot(name,delay=2):
    time.sleep(delay)
    shot(name)
    dump()
    (out/(name+'.xml')).write_bytes((out/'last-window.xml').read_bytes())

try:
    adb('install','--no-incremental','tidelilt.apk',timeout=90)
    sh('settings put secure immersive_mode_confirmations confirmed; settings put global hide_error_dialogs 1; settings put global anr_show_background 0; wm size 720x1560; wm density 300; settings put system accelerometer_rotation 0; settings put system user_rotation 0; cmd uimode night yes')
    sh(f'cmd locale set-app-locales {app} --user 0 --locales zh-CN')
    sh('settings put global sysui_demo_allowed 1; am broadcast -a com.android.systemui.demo -e command enter; am broadcast -a com.android.systemui.demo -e command clock -e hhmm 0941; am broadcast -a com.android.systemui.demo -e command notifications -e visible false')
    print(adb('root').decode(),flush=True)
    adb('wait-for-device')
    app_albums = f'/data/media/0/Android/data/{app}/files/albums'
    sh(f'mkdir -p {app_albums}')
    adb('push', 'tools/promo-demo/雨夜电台', app_albums+'/', timeout=60)
    sh(f'chown -R media_rw:media_rw {app_albums}; chmod -R a+rX {app_albums}')

    sh(f'input keyevent 224; wm dismiss-keyguard; am start -n {app}/com.asmr.player.MainActivity')
    time.sleep(13)
    tap('允许','Allow',required=False)
    tap('跳过','Skip','稍后','知道了','Got it',required=False)
    tap('首页','主页','Home')
    ready_shot('01-home')
    tap('本地库','Local Library','Local library','Library')
    time.sleep(7)
    ready_shot('02-library')
    tap('雨夜电台',partial=True)
    ready_shot('03-album')
    tap('01 雨落窗边',partial=True)
    ready_shot('04-mini-player',5)
    # The compact mini player is the circular artwork at the right of the bottom bar.
    sh('input tap 631 1414')
    time.sleep(2)
    sh('input tap 339 1410')
    time.sleep(3)
    tap('Got it','知道了',required=False)
    ready_shot('05-player',4)
    tap('Choose subtitles','选择字幕',required=False)
    ready_shot('06-subtitle-sources')
    sh('input keyevent 4')
    time.sleep(2)
    if tap('音效面板','音效器','Sound effects panel','Sound Effects Panel',partial=True,required=False):
        ready_shot('07-effects')
        sh('input keyevent 4')
        time.sleep(2)
    if tap('欢迎来到雨夜电台','把音量调到舒服的位置','听雨落在窗沿上','远处的声音慢慢安静下来','在这里停一停','让这一刻再长一点',partial=True,required=False):
        ready_shot('08-lyrics')
    sh('settings put system user_rotation 1')
    ready_shot('09-phone-landscape',4)
    sh('wm size 800x1200; wm density 160')
    ready_shot('10-tablet-landscape',5)
except Exception:
    shot('error')
    raise
