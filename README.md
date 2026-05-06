# 🍽️ Interactive Menu with API

A beautiful and functional menu website with interactive editing capabilities and cloud data storage.

## ✨ Features

- 🍽️ **Interactive menu sections** (Breakfast, Lunch, Drinks, Fruits)
- ✏️ **Add new items** to menu with auto-save
- 🗑️ **Delete existing items** with instant updates
- 📝 **Edit dish names** in real-time
- 📱 **Responsive design** for mobile devices
- 🎨 **Modern UI** with smooth animations
- ☁️ **Cloud storage** via Upstash Redis
- 👥 **Shared access** - changes visible to all users
- 🔄 **Real-time synchronization**

## 🚀 Deployment on Vercel

### Step 1: Set Up Upstash Redis

1. Go to [https://console.upstash.com/](https://console.upstash.com/)
2. Create a new Redis Database
3. Copy **UPSTASH_REDIS_REST_URL** and **UPSTASH_REDIS_REST_TOKEN**

### Step 2: Automatic Deployment via Git

1. **Create a new repository on GitHub**
2. **Upload project files** to repository:
   ```bash
   git clone YOUR_REPO_URL
   cd your-repo-name
   # Copy all files from menu folder
   git add .
   git commit -m "Initial commit"
   git push
   ```

3. **Go to [vercel.com](https://vercel.com)**
4. **Connect your GitHub account**
5. **Import project:**
   - Framework Preset: **Other** or **Static Site**
   - Build Command: leave empty
   - Output Directory: leave as is

6. **Add environment variables in Vercel:**
   - Go to **Settings → Environment Variables**
   - Add:
     ```
     UPSTASH_REDIS_REST_URL = your_redis_url_here
     UPSTASH_REDIS_REST_TOKEN = your_redis_token_here
     ```

7. **Deploy** - Vercel will automatically deploy your project

### Step 3: Manual Deployment via Vercel CLI

```bash
# Install Vercel CLI
npm i -g vercel

# In project folder
vercel

# For production
vercel --prod
```

## 🛠️ Local Setup

### With Node.js:
```bash
npm install
npm run dev
```

### Simple way:
Open `index.html` directly in your browser

## 📁 Project Structure

```
menu/
├── index.html              # 🏠 Main page
├── api/
│   └── menu.js             # 🔌 API for Redis operations
├── package.json            # 📦 Project settings
├── vercel.json             # ⚙️ Vercel configuration
├── .env.example            # 📋 Environment variables example
├── .gitignore              # 🚫 Files to ignore in Git
└── README.md               # 📖 Documentation
```

## 🔧 Technologies

- **Frontend:** HTML5, CSS3 (with CSS variables and Grid), Vanilla JavaScript
- **Backend API:** Vercel Serverless Functions
- **Database:** Upstash Redis (serverless)
- **Hosting:** Vercel
- **Fonts:** Google Fonts (Comfortaa)

## 📱 Browser Support

All modern browsers are supported:
- ✅ Chrome/Edge 60+
- ✅ Firefox 55+
- ✅ Safari 12+
- ✅ Mobile browsers

## 🔌 API Documentation

### Get all menu items
```javascript
GET /api/menu
Response: { "id1": { "title": "Dish Name", "category": "breakfast" }, ... }
```

### Add new item
```javascript
POST /api/menu
Body: { "id": "unique_id", "title": "Dish Name", "category": "breakfast" }
```

### Update item
```javascript
PUT /api/menu
Body: { "id": "existing_id", "title": "New Name" }
```

### Delete item
```javascript
DELETE /api/menu
Body: { "id": "existing_id" }
```

## 🎯 Usage

1. **Click on a section** to expand/collapse
2. **Press the "+" button** to add a new item
3. **Enter the name** and press ✓ to save
4. **Click on ✏️** to edit an existing item
5. **Click on 🗑️** to delete an item

## 🔄 Synchronization

- All changes **automatically saved** to cloud
- Data **shared across all users**
- **Data loaded from server** on page refresh

## 🚨 Known Limitations

- No authentication - anyone can edit
- Redis plan limitations (Upstash)
- Requires active internet connection

## 🔮 Future Improvements

- 🔐 User authentication and roles
- 📊 Menu usage statistics
- 🔔 Push notifications for changes
- 📤 Menu export/import
- 🎨 Theme customization
- 📷 Add photos to dishes

## 📞 Support

If you encounter issues:

1. **Check environment variables** in Vercel
2. **Check logs** in Vercel Dashboard
3. **Open browser console** for JavaScript errors
4. **Check connection** to Upstash Redis

## 📄 License

MIT License - free to use for personal and commercial projects.

---

**Created with ❤️ for convenient menu management**

🌟 **Star this repository on GitHub if you liked it!**
