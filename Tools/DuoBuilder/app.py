"""Windows GUI and unattended verification entry point."""
import argparse
import ctypes
import os
from pathlib import Path
import queue
import re
import sys
import threading
import tkinter as tk
from tkinter import filedialog, messagebox, ttk
import webbrowser
import winreg

import builder
from resources import detect

TITLE='仙剑三 · 双屏打包工具 v1.9 Beta'
INK='#163f40'
JADE='#12665c'
MUTED='#526966'
PAPER='#f5f5ed'
GOLD='#efcd84'
FONT='Microsoft YaHei UI'
GAMES={'PAL3':'仙剑奇侠传三','PAL3A':'问情篇'}

def discover():
    roots=[]
    try:
        with winreg.OpenKey(winreg.HKEY_CURRENT_USER,r'Software\Valve\Steam') as k:
            roots.append(Path(winreg.QueryValueEx(k,'SteamPath')[0]))
    except OSError:
        pass
    for letter in 'CDEFGH':
        roots.extend([Path(letter+':/Steam'),Path(letter+':/SteamLibrary')])
    roots.append(Path(os.getenv('ProgramFiles(x86)','C:/Program Files (x86)'))/'Steam')
    for root in list(roots):
        try:
            text=(root/'steamapps/libraryfolders.vdf').read_text('utf-8')
            roots.extend(Path(p.replace('\\\\','\\')) for p in re.findall(r'"path"\s+"([^"]+)"',text))
        except (OSError,UnicodeError):
            continue
    result={}
    def register(path):
        try:
            edition=detect(path)
            if edition:
                paths=result.setdefault(edition,[])
                if path not in paths:
                    paths.append(path)
        except OSError:
            pass
    for root in dict.fromkeys(roots):
        for game in GAMES:
            path=root/'steamapps/common'/game
            register(path)
    drives=ctypes.windll.kernel32.GetLogicalDrives()
    for i in range(26):
        if drives & (1<<i):
            drive=chr(65+i)+':'+os.sep
            if ctypes.windll.kernel32.GetDriveTypeW(drive) not in (2,3):
                continue
            try:
                for path in (Path(drive)/'CubeLibrary/apps').iterdir():
                    register(path)
            except OSError:
                continue
    return {k:list(map(str,v)) for k,v in result.items()}

def explain(error):
    if isinstance(error,builder.Cancelled):
        return '已取消，未输出安装包。'
    if isinstance(error,PermissionError):
        return '无权读写，请更换可写的输出目录，并关闭占用文件的程序。\n'+str(error)
    return str(error) or '文件内容不符合预期，请检查原版游戏与工具版本。'

class Window:
    def __init__(self,root):
        self.root=root
        root.title(TITLE)
        root.configure(bg=PAPER)
        self.busy=False
        self.events=queue.Queue()
        self.stop=threading.Event()
        self.paths=discover()
        self.edition=tk.StringVar(value='PAL3A' if 'PAL3A' in self.paths and 'PAL3' not in self.paths else 'PAL3')
        self.game=tk.StringVar(value=self.paths.get(self.edition.get(),[''])[0])
        self.output=tk.StringVar(value=str(Path.home()/'Pal3Duo'/'APK'))
        self.player=tk.StringVar()
        self.keys=tk.StringVar()
        self.fields=[]
        self.selected=self.edition.get()
        self.folders={}
        self.extras=False
        self.last=None
        header=tk.Frame(root,bg=INK)
        header.pack(fill='x')
        banner=tk.Frame(header,bg=INK)
        banner.pack(fill='x',padx=28,pady=(10,0))
        self.label(banner,TITLE,18,'white',True).pack(side='left')
        self.label(banner,'RP DUO LITE PLUS    /    ARM64',9,GOLD,True).pack(side='right',padx=(25,0))
        notice=tk.Frame(header,bg=INK)
        notice.pack(fill='x',padx=28,pady=(1,9))
        self.label(notice,'双屏项目免费开源，请勿付费购买',10,GOLD).pack(side='left')
        self.label(notice,'github.com/BaruaBee/Pal3.Unity-Duo',10,'#b7ddd2').pack(side='right')
        panel=tk.Frame(root,bg=PAPER)
        panel.pack(fill='both',expand=True,padx=28,pady=(18,22))
        tabs=tk.Frame(panel,bg=PAPER)
        tabs.pack(fill='x',pady=(0,12))
        for game in GAMES:
            button=tk.Radiobutton(tabs,text=GAMES[game]+'     v'+builder.VERSIONS[game],
                indicatoron=False,variable=self.edition,value=game,command=self.change,
                bg='white',fg=INK,activebackground='#e2ece3',selectcolor='#c7e6da',
                relief='flat',offrelief='flat',bd=0,font=(FONT,11,'bold'),pady=10,cursor='hand2')
            button.pack(side='left',expand=True,fill='x',padx=(0,5) if game=='PAL3' else (5,0))
            self.fields.append(button)
        self.row(panel,'原版游戏目录',self.game)
        self.row(panel,'APK 输出目录',self.output)
        self.label(panel,'自动识别 Steam / 方块单机版。可下拉切换目录，输出盘请预留 3 GB。',9,MUTED).pack(anchor='w',pady=4)
        actions=tk.Frame(panel,bg=PAPER)
        actions.pack(fill='x',pady=(4,6))
        self.more=self.button(actions,'＋  离线播放器与签名设置',self.toggle,PAPER,JADE,0)
        self.more.pack(side='left')
        self.button(actions,'上游下载 ↗',lambda:webbrowser.open(builder.RELEASE),PAPER,JADE,0).pack(side='right')
        self.options=tk.Frame(panel,bg=PAPER)
        self.row(self.options,'离线播放器',self.player,True)
        self.row(self.options,'旧签名目录',self.keys)
        self.label(self.options,'留空时自动下载并校验播放器，签名保存在本机。旧签名目录需有 local.p12 和 key.pass。',9,MUTED).pack(anchor='w',pady=(0,8))
        self.status=tk.Frame(panel,bg='white')
        self.status.pack(fill='x',pady=(4,15))
        line=tk.Frame(self.status,bg='white')
        line.pack(fill='x',padx=16,pady=(12,6))
        self.phase=self.label(line,'准备就绪',11,INK,True)
        self.phase.pack(side='left')
        self.percent=self.label(line,'0%',10,JADE,True)
        self.percent.pack(side='right')
        style=ttk.Style()
        style.theme_use('clam')
        style.configure('J.Horizontal.TProgressbar',troughcolor='#e5ede9',background=JADE,lightcolor=JADE,
                        darkcolor=JADE,borderwidth=0,thickness=7)
        self.bar=ttk.Progressbar(self.status,style='J.Horizontal.TProgressbar',maximum=100)
        self.bar.pack(fill='x',padx=16)
        self.detail=self.label(self.status,'首次使用会从 GitHub 下载约 245 MB 的播放器，也可选择离线 ZIP。',9,MUTED)
        self.detail.pack(anchor='w',padx=16,pady=(8,13))
        bottom=tk.Frame(panel,bg=PAPER)
        bottom.pack(fill='x')
        self.go=self.button(bottom,'开始打包',self.start,JADE,'white',26)
        self.go.pack(side='right')
        self.open=self.button(bottom,'打开输出目录',lambda:os.startfile(str(self.last.parent)),'#e1eae3',INK,12)
        self.open.pack(side='right',padx=10)
        self.open.config(state='disabled')
        self.button(bottom,'签名备份说明',self.backup,PAPER,JADE,0).pack(side='left')
        root.protocol('WM_DELETE_WINDOW',self.close)
        root.update_idletasks()
        root.minsize(max(root.winfo_reqwidth(),int(root.winfo_fpixels('1i')*7.45)),root.winfo_reqheight())
        root.after(80,self.poll)

    def label(self,parent,text,size,color,bold=False):
        return tk.Label(parent,text=text,bg=parent['bg'],fg=color,font=(FONT,size,'bold' if bold else 'normal'),anchor='w')

    def button(self,parent,text,fn,bg,fg,pad=12):
        return tk.Button(parent,text=text,command=fn,font=(FONT,10,'bold'),bd=0,relief='flat',
                         bg=bg,fg=fg,padx=pad,pady=8,cursor='hand2',activebackground='#cae2d8',activeforeground=INK)

    def row(self,parent,title,var,file=False):
        row=tk.Frame(parent,bg=PAPER)
        row.pack(fill='x',pady=6)
        self.label(row,title,10,INK,True).pack(side='left')
        def choose():
            if file:
                path=filedialog.askopenfilename(title='选择 Pal3.Unity v0.99.4 播放器',filetypes=[('播放器','*.zip *.apk')])
            else:
                path=filedialog.askdirectory(title=title,initialdir=var.get() or str(Path.home()),mustexist=var is not self.output)
            if path:
                if var is self.game:
                    self.select_game(path)
                else:
                    var.set(os.path.normpath(path))
        button=self.button(row,'浏览…',choose,'#e1eae3',INK)
        button.pack(side='right')
        if var is self.game:
            self.game_field=field=ttk.Combobox(row,textvariable=var,font=(FONT,10),width=41,
                                               values=self.paths.get(self.selected,[]))
        else:
            field=tk.Entry(row,textvariable=var,relief='flat',font=(FONT,10),width=43,bg='white',fg=INK,
                           highlightbackground='#d8e3db',highlightthickness=1,highlightcolor=JADE)
        field.pack(side='right',expand=True,fill='x',padx=12,ipady=7)
        self.fields.extend((button,field))

    def select_game(self,path):
        found=detect(Path(path))
        if found and found!=self.selected:
            self.edition.set(found)
            self.change()
        self.game.set(os.path.normpath(path))

    def change(self):
        if self.edition.get()==self.selected:
            return
        self.folders[self.selected]=(self.game.get(),self.player.get(),self.keys.get())
        self.selected=self.edition.get()
        self.game_field.configure(values=self.paths.get(self.selected,[]))
        vals=self.folders.get(self.selected,(self.paths.get(self.selected,[''])[0],'',''))
        for field,value in zip((self.game,self.player,self.keys),vals):
            field.set(value)
        self.open.config(state='disabled')
        self.update(0,'准备就绪','所选游戏为 '+GAMES[self.selected])

    def toggle(self):
        self.extras=not self.extras
        if self.extras:
            self.options.pack(fill='x',before=self.status)
        else:
            self.options.pack_forget()
        self.more.config(text=('－  ' if self.extras else '＋  ')+'离线播放器与签名设置')
        self.root.update_idletasks()
        self.root.minsize(max(self.root.winfo_width(),self.root.winfo_reqwidth()),self.root.winfo_reqheight())

    def backup(self):
        folder=self.keys.get() or str(builder.HOME/'keys'/self.edition.get())
        messagebox.showinfo('本地签名','默认首次打包会生成个人密钥。要覆盖安装，请一直使用同一套签名。换电脑时请私下备份整个目录，勿公开分享。\n\n'+folder+
            '\n\n以前用构建脚本打包过，可在签名设置中选择原来的构建目录。请先备份掌机存档。正传存档写入合击技记录后将升级为 v7，v0.99.3 无法读取。')

    def update(self,pct,phase,detail):
        self.bar['value']=pct
        self.percent.config(text=str(pct)+'%')
        self.phase.config(text=phase)
        self.detail.config(text=detail if len(detail)<=72 else '…'+detail[-69:])

    def start(self):
        if self.busy:
            self.stop.set()
            self.go.config(text='正在取消…',state='disabled')
            return
        path=self.game.get().strip().strip('"')
        if path:
            self.select_game(path)
        args=[v.get().strip().strip('"') for v in (self.edition,self.game,self.output,self.player,self.keys)]
        self.stop.clear()
        self.busy=True
        self.source=''
        self.go.config(text='取消打包')
        self.open.config(state='disabled')
        for f in self.fields:
            f.config(state='disabled')
        def worker():
            last=-1
            def progress(n,phase,detail):
                nonlocal last
                if n!=last:
                    last=n
                    self.events.put(('status',(n,phase,detail)))
            def check():
                if self.stop.is_set():
                    raise builder.Cancelled()
            try:
                path,_=builder.build(*args,progress,check)
                self.events.put(('done',path))
            except Exception as exc:
                self.events.put(('cancel' if isinstance(exc,builder.Cancelled) else 'error',explain(exc)))
        threading.Thread(target=worker,daemon=False).start()

    def poll(self):
        while not self.events.empty():
            action,data=self.events.get_nowait()
            if action=='status':
                if data[0]==16:
                    self.source=data[1]
                self.update(*data)
                continue
            self.busy=False
            self.go.config(text='开始打包',state='normal')
            for f in self.fields:
                f.config(state='normal')
            if action=='done':
                self.last=data
                self.open.config(state='normal')
                messagebox.showinfo('打包完成',self.source+'\n已签名并校验资源。\n\n'+str(data)+'\n\n含个人游戏资源，请勿公开分享。')
            else:
                self.update(0,'已取消' if action=='cancel' else '打包未完成',data.splitlines()[0])
                if action=='error':
                    messagebox.showerror('打包未完成',data)
        self.root.after(80,self.poll)

    def close(self):
        if self.busy:
            if messagebox.askyesno('打包进行中','取消本次打包并清理临时文件？'):
                self.start()
        else:
            self.root.destroy()

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument('--edition',choices=list(GAMES))
    for name in ('game','output','player','keys'):
        parser.add_argument('--'+name,default='')
    parser.add_argument('--self-test',action='store_true')
    args=parser.parse_args()
    if args.game and not args.edition:
        args.edition=detect(Path(args.game))
        if not args.edition:
            print('无法识别作品，请确认所选目录。',file=sys.stderr)
            return 1
    if args.edition:
        last=-1
        def progress(n,phase,detail):
            nonlocal last
            if n!=last:
                print(n,phase,detail,flush=True)
                last=n
        try:
            path,cert=builder.build(args.edition,args.game,args.output,args.player,args.keys,progress,lambda:None)
            print(path,cert)
        except Exception as exc:
            print(explain(exc),file=sys.stderr)
            return 1
        return 0
    ctypes.windll.user32.SetProcessDPIAware()
    root=tk.Tk()
    if args.self_test:
        root.withdraw()
    ui=Window(root)
    if args.self_test:
        ui.toggle()
        for name in GAMES:
            ui.edition.set(name)
            ui.change()
            builder.runtime(name,lambda:None)
            for path in ui.paths.get(name,[]):
                if detect(Path(path))!=name:
                    raise ValueError('自动识别结果与目录不一致')
        root.update_idletasks()
        root.destroy()
    else:
        root.mainloop()
    return 0

if __name__=='__main__':
    raise SystemExit(main())
