python -m venv venv

# 2. 激活虚拟环境
# macOS/Linux
source venv/bin/activate
# Windows
venv\Scripts\activate

# 3. 安装依赖--在虚拟环境的安装，不会破坏系统python环境
#pip install numpy pandas torch jupyter 
# 可选。 直接按 5来安装即可

# 4. 导出依赖列表
pip freeze > requirements.txt

deactivate  // 退出虚拟环境
# 5. 在其他环境安装
pip install -r requirements.txt

// 安装后，后续
cd  ~/xxx/ 项目地址
. venv/bin/activate
python3 xxx.py

deactivate

最后可以删除虚拟环境
rm -rf venv

