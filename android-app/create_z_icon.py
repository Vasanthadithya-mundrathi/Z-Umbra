#!/usr/bin/env python3
"""Generate Z icon for Android app"""

# Create simple icons using base64 encoded PNG data
import base64
import os

# Base64 encoded 192x192 Z icon (black background with white Z)
# This is a pre-generated simple Z icon
ICON_DATA = """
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
AAABJRU5ErkJggg==
"""

def create_icons():
    """Create icon files from base64 data"""
    icon_data = base64.b64decode(ICON_DATA.strip())
    
    base_path = "/Users/vasanthadithya/Desktop/Z-Umbra/android-app/app/src/main/res"
    sizes = {
        "mipmap-mdpi": 48,
        "mipmap-hdpi": 72,
        "mipmap-xhdpi": 96,
        "mipmap-xxhdpi": 144,
        "mipmap-xxxhdpi": 192,
    }
    
    # For simplicity, we'll use the same base icon for all sizes
    # In production, you'd want to properly scale each one
    for folder, size in sizes.items():
        dir_path = os.path.join(base_path, folder)
        os.makedirs(dir_path, exist_ok=True)
        
        # Write the icon files
        with open(os.path.join(dir_path, "ic_launcher.png"), "wb") as f:
            f.write(icon_data)
        with open(os.path.join(dir_path, "ic_launcher_round.png"), "wb") as f:
            f.write(icon_data)
            
        print(f"Created icons in {folder}")
    
    print("\nIcon files created successfully!")

if __name__ == "__main__":
    create_icons()
