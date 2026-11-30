# Leica Style Camera (갤럭시/안드로이드용 원클릭 라이카 감성 카메라)

갤럭시 스마트폰에서 별도의 복잡한 보정 과정 없이 **원클릭 프리셋**으로 라이카(Leica) 특유의 묵직한 암부, 절제된 하이라이트, 필름 질감의 색감을 적용해 바로 촬영·저장할 수 있는 Android(Kotlin + Jetpack Compose + CameraX) 카메라 앱입니다.

> **참고**: Android 보안 정책(샌드박싱)상 서드파티 앱이 삼성 기본 카메라 앱의 내부 필터나 Camera Assistant 설정을 직접 변경할 수는 없습니다. 따라서 이 앱은 독립된 카메라 앱으로 동작하며, 촬영 시 라이카 스타일의 색감·대비·비네팅·소프트닝을 즉시 적용해 갤러리(`Pictures/LeicaStyleCam`)에 저장합니다.

## 주요 기능

- **원클릭 라이카 스타일 프리셋 5종**
  - **Classic**: 묵직한 암부, 절제된 채도, 따뜻한 필름 톤
  - **Vivid**: 선명한 대비와 깊이 있는 녹색·적색 발색
  - **Mono**: 고대비 흑백 아날로그 모노크롬 계조
  - **Film Soft**: 과도한 디지털 샤프닝을 줄인 부드러운 질감과 은은한 색감
  - **Original**: 필터 미적용 원본
- **실시간 강도(Intensity) 및 노출(EV) 조절**: 프리셋 강도(0~100%)와 노출 보정을 뷰파인더에서 즉시 조절
- **3분할 그리드 & 전/후면 카메라 전환**
- **자동 EXIF 회전 보정 및 갤러리 저장**: 촬영 즉시 `Pictures/LeicaStyleCam` 폴더에 고화질 JPEG(95%)로 저장

## 프리셋 기본 세팅값

| 프리셋 | 대비 (Contrast) | 채도 (Saturation) | 색온도 (Warmth) | 비네팅 (Vignette) |
| :--- | :---: | :---: | :---: | :---: |
| **Classic** | 1.18 | 0.92 | +0.06 | 0.28 |
| **Vivid** | 1.24 | 1.16 | +0.03 | 0.22 |
| **Mono** | 1.32 | 0.00 | 0.00 | 0.35 |
| **Film Soft** | 1.06 | 0.88 | +0.10 | 0.18 |

## 빌드 및 설치 방법

1. **Android Studio** (Ladybug 이상 권장)에서 이 프로젝트 폴더(`leica-style-camera-android`)를 엽니다.
2. Gradle Sync가 완료될 때까지 기다립니다. (compileSdk 35, minSdk 26)
3. 갤럭시 스마트폰에서 **개발자 옵션 → USB 디버깅**을 켠 뒤 PC와 연결합니다.
4. 상단 **Run (▶)** 버튼을 눌러 기기에 바로 설치하거나, `Build > Build Bundle(s) / APK(s) > Build APK(s)`로 APK를 추출해 설치합니다.

## GitHub에 올리는 방법

터미널에서 프로젝트 폴더로 이동한 뒤 아래 명령어를 순서대로 실행하세요.

```bash
cd leica-style-camera-android
git init
git add .
git commit -m "Initial commit: Leica Style Camera Android app"
git branch -M main
git remote add origin https://github.com/<본인_아이디>/<저장소_이름>.git
git push -u origin main
```
