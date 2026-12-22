package com.example.lanfilebox

import org.json.JSONObject

/**
 * Single source of truth for LAN FileBox branding and Dian Sybex Tech contact details
 * shared across the Android Compose UI, local HTTP API, and legacy-compatible Web UI.
 */
object DeveloperInfo {
  const val APP_NAME = "LAN FileBox"
  const val DEVELOPER_NAME = "Dian Sybex Tech"
  const val CREDIT_LINE = "Created by Dian Sybex Tech"

  const val WHATSAPP_NUMBER = "256754851585"
  const val WHATSAPP_DISPLAY = "+256 754 851 585"
  const val WHATSAPP_URL = "https://wa.me/256754851585"

  const val EMAIL = "kakumba19@gmail.com"
  const val EMAIL_URL = "mailto:kakumba19@gmail.com"

  const val WEBSITE_HOST = "diansybextech.site"
  const val WEBSITE_URL = "https://diansybextech.site"

  const val GITHUB_HANDLE = "dian_sybex_tech"
  const val GITHUB_URL = "https://github.com/dian_sybex_tech"

  fun toJsonObject(): JSONObject {
    return JSONObject()
      .put("appName", APP_NAME)
      .put("developer", DEVELOPER_NAME)
      .put("credit", CREDIT_LINE)
      .put("whatsapp", WHATSAPP_NUMBER)
      .put("whatsappDisplay", WHATSAPP_DISPLAY)
      .put("whatsappUrl", WHATSAPP_URL)
      .put("email", EMAIL)
      .put("emailUrl", EMAIL_URL)
      .put("website", WEBSITE_HOST)
      .put("websiteUrl", WEBSITE_URL)
      .put("github", GITHUB_HANDLE)
      .put("githubUrl", GITHUB_URL)
  }
}
