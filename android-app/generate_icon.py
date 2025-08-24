#!/usr/bin/env python3
"""
Generate Z-Umbra app icon in various sizes for Android
"""

from PIL import Image, ImageDraw, ImageFont
import os

def create_z_icon(size):
    """Create a Z icon with given size"""
    # Create image with black background
    img = Image.new('RGBA', (size, size), (0, 0, 0, 255))
    draw = ImageDraw.Draw(img)
    
    # Calculate dimensions for the Z
    padding = size * 0.15
    z_width = size - (2 * padding)
    z_height = size - (2 * padding)
    
    # Define Z shape points (simplified bold Z)
    stroke_width = int(size * 0.15)
    
    # Top horizontal line
    top_left = (padding, padding)
    top_right = (size - padding, padding)
    
    # Diagonal line
    bottom_left = (padding, size - padding)
    
    # Bottom horizontal line
    bottom_right = (size - padding, size - padding)
    
    # Draw the Z shape with thick lines
    # Top horizontal
    draw.line([top_left, top_right], fill=(255, 248, 231, 255), width=stroke_width)
    
    # Diagonal
    draw.line([top_right, bottom_left], fill=(255, 248, 231, 255), width=stroke_width)
    
    # Bottom horizontal  
    draw.line([bottom_left, bottom_right], fill=(255, 248, 231, 255), width=stroke_width)
    
    # Add rounded corners to line ends for smoother look
    corner_radius = stroke_width // 2
    for point in [top_left, top_right, bottom_left, bottom_right]:
        draw.ellipse([
            point[0] - corner_radius, 
            point[1] - corner_radius,
            point[0] + corner_radius, 
            point[1] + corner_radius
        ], fill=(255, 248, 231, 255))
    
    return img

def create_adaptive_icon_layers(size):
    """Create foreground and background layers for adaptive icon"""
    # Background layer - solid black
    background = Image.new('RGBA', (size, size), (0, 0, 0, 255))
    
    # Foreground layer - Z with transparency
    foreground = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    draw = ImageDraw.Draw(foreground)
    
    # Slightly smaller Z for adaptive icon (to account for system masking)
    padding = size * 0.25
    stroke_width = int(size * 0.12)
    
    top_left = (padding, padding)
    top_right = (size - padding, padding)
    bottom_left = (padding, size - padding)
    bottom_right = (size - padding, size - padding)
    
    # Draw Z
    draw.line([top_left, top_right], fill=(255, 248, 231, 255), width=stroke_width)
    draw.line([top_right, bottom_left], fill=(255, 248, 231, 255), width=stroke_width)
    draw.line([bottom_left, bottom_right], fill=(255, 248, 231, 255), width=stroke_width)
    
    # Rounded corners
    corner_radius = stroke_width // 2
    for point in [top_left, top_right, bottom_left, bottom_right]:
        draw.ellipse([
            point[0] - corner_radius, 
            point[1] - corner_radius,
            point[0] + corner_radius, 
            point[1] + corner_radius
        ], fill=(255, 248, 231, 255))
    
    return background, foreground

# Create directories
base_path = "/Users/vasanthadithya/Desktop/Z-Umbra/android-app/app/src/main/res"
icon_configs = [
    ("mipmap-mdpi", 48),
    ("mipmap-hdpi", 72),
    ("mipmap-xhdpi", 96),
    ("mipmap-xxhdpi", 144),
    ("mipmap-xxxhdpi", 192),
]

# Create standard icons
for folder, size in icon_configs:
    dir_path = os.path.join(base_path, folder)
    os.makedirs(dir_path, exist_ok=True)
    
    # Create standard icon
    icon = create_z_icon(size)
    icon.save(os.path.join(dir_path, "ic_launcher.png"))
    
    # Create round icon (same for our design)
    icon.save(os.path.join(dir_path, "ic_launcher_round.png"))
    
    print(f"Created {folder} icons (size: {size}x{size})")

# Create adaptive icon layers (for Android 8+)
for folder, size in icon_configs:
    dir_path = os.path.join(base_path, folder)
    
    # Create larger size for adaptive icons (108dp vs 48dp baseline)
    adaptive_size = int(size * 2.25)
    background, foreground = create_adaptive_icon_layers(adaptive_size)
    
    background.save(os.path.join(dir_path, "ic_launcher_background.png"))
    foreground.save(os.path.join(dir_path, "ic_launcher_foreground.png"))
    
    print(f"Created {folder} adaptive icon layers")

print("\nAll icons generated successfully!")
