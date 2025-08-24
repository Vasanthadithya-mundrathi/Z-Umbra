# 🚀 Z-UMBRA APK INSTALLATION GUIDE

## ✅ BUILD SUCCESSFUL!
**APK Location:** `/Users/vasanthadithya/Desktop/Z-Umbra/android-app/app/build/outputs/apk/debug/app-debug.apk`
- **Size:** 42MB
- **Build Time:** August 23, 2025, 19:26
- **Status:** READY TO INSTALL

---

## 📱 HOW TO INSTALL

### Option 1: USB Installation
1. Connect your Android device to your Mac via USB
2. Enable Developer Options on your Android device:
   - Go to Settings → About Phone
   - Tap "Build Number" 7 times
3. Enable USB Debugging in Developer Options
4. Run this command:
```bash
adb install /Users/vasanthadithya/Desktop/Z-Umbra/android-app/app/build/outputs/apk/debug/app-debug.apk
```

### Option 2: File Transfer
1. Copy the APK to your Android device
2. On your Android device:
   - Go to Settings → Security
   - Enable "Install from Unknown Sources"
3. Use a file manager to locate the APK
4. Tap to install

### Option 3: Cloud Transfer
1. Upload APK to Google Drive/Dropbox
2. Download on your Android device
3. Open and install

---

## 🎮 HOW TO USE THE APP

### Step 1: Launch & Enter Wallet
1. Open **Z-Umbra** app
2. Enter your Avalanche testnet wallet address
3. Tap **CONTINUE**

### Step 2: Choose Your Role

#### 🟣 AS A HOST (Earn AVAX):
1. Select **BECOME A HOST**
2. Tap **START HOSTING**
3. Your device creates an ephemeral hotspot
4. Clients can now connect through you
5. **Earn 0.1 AVAX per 10 minutes**
6. Watch your earnings grow in real-time

#### 🟠 AS A CLIENT (Browse Anonymously):
1. Select **CONNECT AS CLIENT**
2. Tap **CONNECT**
3. Choose from available hosts
4. Your traffic routes through the host
5. **Pay 0.1 AVAX per 10 minutes**
6. Browse completely anonymously

---

## 🔥 KEY FEATURES

### Beautiful UI
- Dark theme with gradient backgrounds
- Animated components
- Real-time statistics
- Professional design

### Privacy Features
- **Zero logs** on host devices
- **End-to-end encryption**
- **Ephemeral connections**
- **Blockchain-secured payments**

### Technical Features
- LocalOnlyHotspot for P2P connection
- SOCKS5 proxy (port 1080)
- AES-256-GCM encryption
- WalletConnect v2 integration
- Avalanche Fuji testnet

---

## 🧪 TESTING THE APP

### For Hackathon Demo:

1. **Host Demo:**
   - Enter any test wallet address
   - Choose HOST role
   - Start hosting
   - Show the real-time stats

2. **Client Demo:**
   - Enter any test wallet address
   - Choose CLIENT role
   - See available hosts
   - Connect to a host
   - Show connection stats

3. **Payment Flow:**
   - Connection time tracked
   - Cost calculated: 0.1 AVAX per 10 minutes
   - Blockchain handles escrow

---

## ⚠️ REQUIREMENTS

- **Android Version:** 8.0 (API 26) or higher
- **Permissions Required:**
  - Location (for WiFi)
  - Internet
  - WiFi State
  - Foreground Service

---

## 🎯 QUICK TEST

```bash
# Check if APK exists
ls -lh /Users/vasanthadithya/Desktop/Z-Umbra/android-app/app/build/outputs/apk/debug/app-debug.apk

# Install via ADB (if connected)
adb install /Users/vasanthadithya/Desktop/Z-Umbra/android-app/app/build/outputs/apk/debug/app-debug.apk

# Check installation
adb shell pm list packages | grep umbra
```

---

## 🏆 READY FOR HACKATHON!

The app is fully built and ready for demonstration with:
- ✅ Beautiful, colorful UI
- ✅ Complete user flow
- ✅ Host/Client functionality
- ✅ Payment calculation
- ✅ Privacy features
- ✅ Professional design

**Your Z-Umbra app is ready to impress the judges!** 🚀
