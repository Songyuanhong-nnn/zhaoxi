# 朝夕 Zhaoxi

<div align="center">

<img src="docs/assets/img/cover-16x9.jpg" alt="朝夕 Zhaoxi" width="100%" />

**한 문장을 일정으로, 작은 마을에서 집중하며, 매일을 나만의 작품으로.**  
로컬 우선 일정 · 습관 · 집중 앱: Android 네이티브 + 크로스 플랫폼 웹 PWA + Windows 데스크톱.

[![Release](https://img.shields.io/github/v/release/Songyuanhong-nnn/zhaoxi?color=0E7C74&label=release)](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest)
[![Platform](https://img.shields.io/badge/platform-Android%208.0%2B%20%C2%B7%20Web%20%C2%B7%20Windows-2BC0AE)](https://songyuanhong-nnn.github.io/zhaoxi/)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.2-7F52FF)](https://kotlinlang.org)

**언어 / Languages:**
[简体中文](README.md) · [English](README.en.md) · [日本語](README.ja.md) · **한국어** · [Deutsch](docs/readme/de.md) · [Français](docs/readme/fr.md) · [Español](docs/readme/es.md) · [Русский](docs/readme/ru.md)

[APK 다운로드](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) · [웹 버전 열기](https://songyuanhong-nnn.github.io/zhaoxi/webapp/) · [공식 사이트](https://songyuanhong-nnn.github.io/zhaoxi/) · [변경 기록](CHANGELOG.md)

</div>

---

## 무엇인가요

朝夕(Zhaoxi)은 **로컬 우선** 일정 · 집중 앱입니다. 한 문장을 넣으면 시간 · 대상 · 유형 · 알림 네 개의 게이트가 숙제 / 시험 / 회의 / 작업으로 나누고 날짜와 시간을 배치합니다. 오늘 · 캘린더 · 집중 · 마이가 서로 연결되며 데이터는 기기에 저장됩니다. 가입 없이 오프라인에서도 사용할 수 있습니다.

- **한 문장 스마트 분해**：시간 / 대상 / 유형 / 알림 네 게이트, 구어체 · 상대 날짜 · 시간대 · 마감 지원
- **오늘과 캘린더**：오늘 일정, 주간 스트립, 월 캘린더, 스마트 계획, 독립 가계부 탭
- **습관과 위젯**：습관 캘린더 + 4×4 위젯, 앱을 열지 않고 체크인
- **집중 · 픽셀 타운**：작업장 타이머로 코인 획득, 8명 생성형 주민의 일정 · 기억 · 대화
- **시간표와 시험**：내장 오프라인 OCR로 시간표 격자와 수험표를 사진에서 추출
- **도구**：영어 단어, 매일 영어 뉴스, 행렬 계산기, 화면 번역, 일기를 한곳에
- **원격 제어와 파일 전송**：같은 Wi-Fi / 핫스팟 / Bluetooth에서 트랙패드 원격 + 사진 · 동영상 · 문서 양방향 전송
- **선택적 AI와 MCP**：OpenAI 호환 모델 연결, 또는 휴대폰 AI 어시스턴트가 MCP로 일정 읽기/쓰기

## 주요 기능

| 모듈 | 기능 |
|---|---|
| 스마트 분해 | 시간 / 대상 / 유형 / 알림 네 게이트, 구어체 · 상대 날짜 · 시간대 · 마감 |
| 오늘 & 캘린더 | 긴급도순 오늘 일정, 주간 스트립, 월 보기, 스마트 계획, 가계부 |
| 습관 & 위젯 | 습관 태그와 체크인 캘린더, 4×4 위젯 열 전환과 확인 후 체크인 |
| 집중 · 타운 | 작업장 타이머로 코인, 8명 주민의 기억 · 일정 · 대화 · 호감도, 함께 집중 |
| 시간표 & 시험 | 오프라인 OCR로 시간표와 수험표 추출, 수업과 시험이 캘린더와 오늘에 반영 |
| 도구 | 휴대폰 원격과 전송, 영어 단어, 영어 뉴스, 행렬 계산, 화면 번역, 일기 |
| 파일 전송 | 전용 파일 채널(TCP 47812 / Bluetooth), 최대 2 GB, SHA-256 검증, 양방향 |
| 업데이트 & 백업 | 앱 내 GitHub Release 확인 및 설치, JSON 내보내기 / 가져오기 |

## v2.14.4 주요 업데이트

- **전 세계 22개 명절, 중국 명절 14개 최우선**: 춘절·원소절·청명·단오·칠석·중추·중양·납팔·동지 등 중국 명절 14개와 발렌타인·부활절·추수감사절·크리스마스 등 세계 명절 8개. **2020–2060 정확한 음력·절기 변환** 내장(윤달 지원, 14,952일 전수 검증), 명절별 전용 장식·주민 축복·미리보기 지원.
- **걸림·끼임 해결과 Y-정렬 렌더링**: 도로가 건축물·농지를 관통하지 않도록 전면 수정, 깊이순 그리기, 소품 충돌 및 빠진 상점·배 추가, 고대비 글자(WCAG 4.5 이상).
- **가로 모드 오터치 방지**: 가로 화면에서는 조이스틱과 상호작용 버튼만 작동하며 화면을 눌러도 이동하지 않습니다.
- **찌낚시로 전면 개편**: 연타 모드 삭제, 찌 움직임을 보고 낚아 올리는 방식. 등급이 높을수록 성공 구간이 좁아지며(36%→12%) **17종 물고기**를 **판매·섭취·친구 선물**로 활용 가능(웹 동기화).
- 산타 모자 지급·팜팜 축하 폭죽·생강과자·생일 케이크, 마을 지도를 타이머 위로 이동하고 바로 심기 버튼 삭제. JUnit **290**개 통과.

## 다운로드와 사용법

### 다운로드

| 플랫폼 | 방법 | 설명 |
|---|---|---|
| Android | [`zhaoxi-v2.14.4.apk`](https://github.com/Songyuanhong-nnn/zhaoxi/releases/latest) | Android 8.0+, arm64-v8a, 약 19.1 MB, 오프라인 OCR 포함 |
| Windows | `zhaoxi-pc-v2.14.4.exe` (Releases) | 더블 클릭 실행, Edge / Chrome 앱 창으로 같은 웹 버전을 엽니다 |
| iPhone / iPad | 웹 버전 열기 → Safari 공유 → 홈 화면에 추가 | PWA, 오프라인 사용 가능; 네이티브 셸은 iOS 소스를 Xcode로 서명 |
| 기타 OS | 브라우저에서 웹 버전 열기 | 크로스 플랫폼 PWA; 같은 Wi-Fi에서 Android 함께 집중과 연결 |

### 세 단계로 시작

1. 설치 후 열고 첫 권한 점검 완료(알림 / 정확한 알람 / 백그라운드, 나중에 가능)
2. 하단 주황색 «＋»를 눌러 한 문장을 입력하고 결과를 확인한 뒤 일정에 추가
3. «마이 → 도구»에서 습관 캘린더, 위젯, 영어 단어, 휴대폰 원격과 전송을 여세요

## 화면

| 오늘 | 마이 · 도구 | 집중 |
|---|---|---|
| <img src="docs/assets/img/shot-today.jpg" width="240" /> | <img src="docs/assets/img/shot-me.jpg" width="240" /> | <img src="docs/assets/img/shot-focus.jpg" width="240" /> |

## 기타

- **데이터와 개인정보**: 기본적으로 모든 데이터는 기기에 저장됩니다. AI와 MCP는 선택 사항이며 JSON 백업으로 기기 이전이 가능합니다.
- **플랫폼 한계**: 웹 버전의 강제 집중은 브라우저 샌드박스 제약을 받습니다(탭 이탈 기록). iOS는 PWA 또는 소스 서명. HarmonyOS NEXT는 Android APK 미지원.
- **빌드**: `gradle :app:testDebugUnitTest`로 250개 단위 테스트, `gradle :app:assembleRelease`로 APK. 웹 버전은 `webapp/`(Node 18+, `node webapp/server.mjs`로 LAN 방).
- **기술 스택**: JDK 21 · Gradle 8.13 · AGP 8.12 · Kotlin 2.2 · Jetpack Compose; minSdk 26, targetSdk 35.
- **변경 기록**: 버전별 변경은 [CHANGELOG.md](CHANGELOG.md). 현재 v2.14.4.

---

작성자: Banana · [GitHub](https://github.com/Songyuanhong-nnn)
