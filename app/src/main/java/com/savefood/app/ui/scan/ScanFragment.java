package com.savefood.app.ui.scan;

import android.Manifest;
import android.app.DatePickerDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Rect;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Log;
import android.view.HapticFeedbackConstants;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.ImageProxy;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.korean.KoreanTextRecognizerOptions;
import com.savefood.app.MainActivity;
import com.savefood.app.R;
import com.savefood.app.data.FoodRepository;
import com.savefood.app.data.GroqChat;
import com.savefood.app.data.UserPrefs;
import com.savefood.app.model.FoodItem;
import com.savefood.app.util.FoodIcons;
import com.savefood.app.util.UiUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 식품 스캔/등록 화면.
 *  - 식재료: 포장 없는 식재료 사진 → FoodClassifier(팀 학습 모델) 후보 → 식품명·기한·보관 장소 채움
 *           모델이 없거나 틀리면 "자주 사는 품목" 칩(FoodCatalog)으로 바로 고른다
 *  - 가격표: 진열대 가격표 사진 → OCR → PriceTagParser(큰 글자 품명) 후보 → 식품명 채움
 *  - 영수증: 사진 → OCR → ReceiptParser(품명·수량, 구매일) → 골라서 한꺼번에 등록
 *  - 소비기한: 두 번 촬영. ① 포장지 날짜 → OCR → ExpiryDateParser(날짜 정규화) 후보 → 기한 칸
 *           ② 포장지 제품명 → OCR → PriceTagParser(큰 글자) 후보 → 식품명 칸
 *           이름과 날짜는 포장의 다른 면에 있기 쉬워서 따로 찍는다. ②는 건너뛰고 직접 입력할 수 있다
 *  - 처음 들어오면 사용 가이드(ScanGuide)를 보여 준다("다시 보지 않기" 전까지)
 *  - 카메라 촬영 또는 "사진" 버튼(갤러리)으로 입력. 결과는 모두 "추정"이며 사용자가 확인한다
 *  - 가격표·포장지 이름·영수증은 기계 파서 결과를 먼저 보여 주고, Groq AI(ScanAiClient)가
 *    OCR 원문의 잡음·오타를 정리한 결과로 바꿔 채운다(키가 없거나 실패하면 기계 결과 그대로)
 *  - 카메라 세부 사항은 CameraController 가 맡는다
 */
public class ScanFragment extends Fragment {

    private static final String TAG = "ScanFragment";
    /** 가격표·포장지 품명 후보 칩 최대 개수(잘린 이름을 채운 후보 포함) */
    private static final int MAX_NAME_CHOICES = 5;

    private enum Mode { FOOD, PRICE_TAG, RECEIPT, EXPIRY }

    /** 소비기한 모드의 촬영 단계: ① 날짜 → ② 식품명 */
    private enum ExpiryStep { DATE, NAME }

    private PreviewView previewView;
    private CameraController camera;
    private TextRecognizer recognizer;
    @Nullable private FoodClassifier classifier;
    private Mode mode = Mode.FOOD;
    private ExpiryStep expiryStep = ExpiryStep.DATE;

    private Button btnCapture;
    private ImageButton btnFlash;
    private TextView tvHint, tvResult;
    private ChipGroup chipsCandidates, chipsQuick;
    private View scrollQuick, rowExpiryStep, btnExpiryRedo;
    private TextView tvExpiryStep;
    private Button btnExpirySkip;
    private TextInputEditText etName, etExpiry, etQuantity;
    private TextInputLayout tilExpiry, tilName;
    private ChipGroup chipsStatus;
    private MaterialButtonToggleGroup toggleLocation;

    private final ScanAiClient ai = new ScanAiClient();
    /** 촬영·모드 변경마다 올려서, 늦게 도착한 AI 결과를 버린다 */
    private int scanSeq = 0;

    private LocalDate expiry = LocalDate.now().plusDays(7);
    /** 기한을 포장지에서 읽었거나 직접 골랐으면, 품목을 바꿔도 기본 일수로 덮어쓰지 않는다 */
    private boolean expiryFixed = false;

    private final ActivityResultLauncher<String> permissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) startCamera();
                else showNoPermission();
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> pickPhoto =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) recognizeFile(uri);
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_scan, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        previewView = view.findViewById(R.id.preview);
        btnCapture = view.findViewById(R.id.btn_capture);
        btnFlash = view.findViewById(R.id.btn_flash);
        tvHint = view.findViewById(R.id.tv_camera_hint);
        tvResult = view.findViewById(R.id.tv_scan_result);
        chipsCandidates = view.findViewById(R.id.chips_candidates);
        chipsQuick = view.findViewById(R.id.chips_quick);
        scrollQuick = view.findViewById(R.id.scroll_quick);
        rowExpiryStep = view.findViewById(R.id.row_expiry_step);
        tvExpiryStep = view.findViewById(R.id.tv_expiry_step);
        btnExpiryRedo = view.findViewById(R.id.btn_expiry_redo);
        btnExpirySkip = view.findViewById(R.id.btn_expiry_skip);
        etName = view.findViewById(R.id.et_name);
        etExpiry = view.findViewById(R.id.et_expiry);
        tilExpiry = view.findViewById(R.id.til_expiry);
        tilName = view.findViewById(R.id.til_name);
        etQuantity = view.findViewById(R.id.et_quantity);
        chipsStatus = view.findViewById(R.id.chips_status);
        toggleLocation = view.findViewById(R.id.toggle_location);

        recognizer = TextRecognition.getClient(new KoreanTextRecognizerOptions.Builder().build());
        if (FoodClassifier.isAvailable(requireContext())) {
            try {
                classifier = new FoodClassifier(requireContext());
            } catch (Exception e) {
                Log.e(TAG, "식재료 모델을 불러오지 못함", e);
            }
        }
        camera = new CameraController(requireContext(), getViewLifecycleOwner(), previewView);

        setupQuickChips();
        updateExpiryText();
        etExpiry.setOnClickListener(v -> showDatePicker());
        btnCapture.setOnClickListener(v -> onCaptureClicked());
        btnFlash.setOnClickListener(v -> btnFlash.setSelected(camera.toggleTorch()));
        view.findViewById(R.id.btn_gallery).setOnClickListener(v -> pickPhoto.launch(
                new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()));
        view.findViewById(R.id.btn_register).setOnClickListener(v -> register());
        view.findViewById(R.id.btn_guide).setOnClickListener(v -> ScanGuide.show(requireContext()));
        btnExpiryRedo.setOnClickListener(v -> setExpiryStep(ExpiryStep.DATE));
        btnExpirySkip.setOnClickListener(v -> onExpirySideButton());

        MaterialButtonToggleGroup toggleMode = view.findViewById(R.id.toggle_mode);
        toggleMode.addOnButtonCheckedListener((group, id, checked) -> {
            if (!checked) return;
            if (id == R.id.btn_mode_receipt) setMode(Mode.RECEIPT);
            else if (id == R.id.btn_mode_expiry) setMode(Mode.EXPIRY);
            else if (id == R.id.btn_mode_price) setMode(Mode.PRICE_TAG);
            else setMode(Mode.FOOD);
        });
        setMode(Mode.FOOD);

        if (hasCameraPermission()) startCamera();
        else permissionLauncher.launch(Manifest.permission.CAMERA);
        if (savedInstanceState == null) ScanGuide.showIfNeeded(requireContext());
    }

    @Override
    public void onResume() {
        super.onResume();
        // 설정 화면에서 권한을 켜고 돌아온 경우
        if (camera != null && !camera.isStarted() && hasCameraPermission()) startCamera();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (recognizer != null) recognizer.close();
        if (classifier != null) classifier.close();
        classifier = null;
        if (camera != null) camera.close();
        camera = null;
    }

    // ---------------- 카메라 ----------------
    private boolean hasCameraPermission() {
        return ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void startCamera() {
        camera.start(new CameraController.StartListener() {
            @Override
            public void onStarted(boolean hasFlash) {
                btnFlash.setVisibility(hasFlash ? View.VISIBLE : View.GONE);
                applyModeText();   // 안내 문구 다시 적용
            }

            @Override
            public void onError(Exception e) {
                toast("카메라를 시작할 수 없어요");
            }
        });
    }

    private void showNoPermission() {
        tvHint.setText("카메라 권한이 필요해요 (사진 불러오기·직접 입력은 가능)");
        btnCapture.setText("카메라 권한 허용");
    }

    private void setMode(Mode newMode) {
        mode = newMode;
        expiryStep = ExpiryStep.DATE;
        cancelAi();
        tvResult.setVisibility(View.GONE);
        chipsCandidates.setVisibility(View.GONE);
        scrollQuick.setVisibility(mode == Mode.FOOD ? View.VISIBLE : View.GONE);
        applyModeText();
    }

    /** 모드·단계에 맞게 촬영 버튼과 안내 문구를 바꾼다. */
    private void applyModeText() {
        rowExpiryStep.setVisibility(mode == Mode.EXPIRY ? View.VISIBLE : View.GONE);
        if (mode == Mode.EXPIRY) applyExpiryStepText();
        if (camera == null) return;
        if (!hasCameraPermission()) {
            showNoPermission();
            return;
        }
        if (mode == Mode.RECEIPT) {
            btnCapture.setText("🧾 영수증 촬영");
            tvHint.setText("영수증 전체가 보이게 맞춰 주세요");
        } else if (mode == Mode.EXPIRY && expiryStep == ExpiryStep.NAME) {
            btnCapture.setText("🏷 ② 식품명 촬영");
            tvHint.setText("포장지의 제품 이름을 크게 찍어 주세요");
        } else if (mode == Mode.EXPIRY) {
            btnCapture.setText("📅 ① 소비기한 촬영");
            tvHint.setText("포장지의 날짜 부분을 가까이 찍어 주세요");
        } else if (mode == Mode.PRICE_TAG) {
            btnCapture.setText("🏷 가격표 촬영");
            tvHint.setText("가격표 하나가 화면에 꽉 차게 찍어 주세요");
        } else {
            btnCapture.setText("📷 식재료 촬영");
            tvHint.setText(classifier != null ? "식재료 하나를 가운데에 놓아 주세요"
                    : "사진 인식 준비 중 · 아래 품목을 눌러 주세요");
        }
    }

    private void onCaptureClicked() {
        if (!hasCameraPermission()) requestPermissionAgain();
        else capture();
    }

    /** 한 번 거부했으면 다시 묻고, "다시 묻지 않음"이면 앱 설정으로 보낸다. */
    private void requestPermissionAgain() {
        if (shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)) {
            permissionLauncher.launch(Manifest.permission.CAMERA);
        } else {
            Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", requireContext().getPackageName(), null));
            startActivity(intent);
            toast("권한 → 카메라를 허용해 주세요");
        }
    }

    private void capture() {
        boolean started = camera.takePicture(new ImageCapture.OnImageCapturedCallback() {
            @Override
            public void onCaptureSuccess(@NonNull ImageProxy image) {
                // 미리보기에 보이던 부분만 읽는다(옆 가격표 글자가 섞이지 않게)
                InputImage input = CameraController.toInputImage(image);
                if (input == null) {
                    image.close();
                    return;
                }
                recognize(input, image::close);
            }

            @Override
            public void onError(@NonNull ImageCaptureException exception) {
                Log.e(TAG, "촬영 실패", exception);
                toast("촬영에 실패했어요");
            }
        });
        if (!started) toast("카메라가 준비되지 않았어요 (권한을 확인하세요)");
        else btnCapture.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private void recognizeFile(@NonNull Uri uri) {
        try {
            recognize(InputImage.fromFilePath(requireContext(), uri), () -> { });
        } catch (Exception e) {
            Log.e(TAG, "사진을 열 수 없음", e);
            toast("사진을 열 수 없어요");
        }
    }

    /** 현재 모드에 맞게 인식한다. 끝나면 done 을 호출(촬영 이미지 닫기). */
    private void recognize(@NonNull InputImage image, @NonNull Runnable done) {
        if (mode != Mode.FOOD) {
            Mode shotMode = mode;
            ExpiryStep shotStep = expiryStep;
            recognizer.process(image)
                    .addOnSuccessListener(text -> {
                        // 인식 중에 모드나 단계를 바꿨으면 결과를 버린다
                        if (!isAdded() || mode != shotMode || expiryStep != shotStep) return;
                        if (shotMode == Mode.RECEIPT) applyReceipt(text);
                        else if (shotMode == Mode.EXPIRY && shotStep == ExpiryStep.NAME) applyExpiryName(text);
                        else if (shotMode == Mode.EXPIRY) applyExpiry(text);
                        else applyPriceTag(text);
                    })
                    .addOnFailureListener(e -> {
                        Log.e(TAG, "OCR 실패", e);
                        toast("글자를 인식하지 못했어요");
                    })
                    .addOnCompleteListener(t -> done.run());
        } else if (classifier != null) {
            classifier.classify(image)
                    .addOnSuccessListener(this::showCandidates)
                    .addOnFailureListener(e -> {
                        Log.e(TAG, "분류 실패", e);
                        toast("식재료를 알아보지 못했어요");
                    })
                    .addOnCompleteListener(t -> done.run());
        } else {
            done.run();
            toast("사진 인식은 준비 중이에요. 아래 품목 칩에서 골라 주세요");
        }
    }

    // ---------------- 식재료 ----------------
    private void setupQuickChips() {
        List<String> catalogNames = new ArrayList<>();
        for (FoodCatalog.Entry e : FoodCatalog.all()) catalogNames.add(e.name);
        List<String> favorites = UserPrefs.get(requireContext()).favoriteFoods();

        // 온보딩에서 고른 "자주 먹는 식품"을 맨 앞에(초록 테두리), 나머지는 기존 품목표 순서
        for (String name : QuickFoodOrder.order(favorites, catalogNames)) {
            Chip chip = new Chip(requireContext());
            FoodIcons.chip(chip, name, name);
            chip.setCheckable(true);
            if (favorites.contains(name)) {
                chip.setChipStrokeColorResource(R.color.green);
                chip.setChipStrokeWidth(UiUtils.dp(requireContext(), 2));
            }
            chip.setOnClickListener(v -> applyFood(name));
            chipsQuick.addView(chip);
        }
    }

    private void showCandidates(List<FoodClassifier.Guess> guesses) {
        if (!isAdded()) return;
        List<String> names = new ArrayList<>(), notes = new ArrayList<>();
        for (FoodClassifier.Guess g : guesses) {
            names.add(g.name);
            notes.add(String.format(Locale.KOREA, "%.0f%%", g.confidence * 100));
        }
        showChoices(names, notes, "식재료를 알아보지 못했어요. 직접 입력해 주세요");
    }

    /** 후보를 칩으로 보여 주고 첫 번째를 바로 채운다. 칩을 누르면 그 후보로 바꾼다. notes 는 이름 뒤에 붙일 말(없으면 null). */
    private void showChoices(List<String> names, @Nullable List<String> notes, String emptyMessage) {
        if (names.isEmpty()) {
            chipsCandidates.removeAllViews();
            chipsCandidates.setVisibility(View.GONE);
            toast(emptyMessage);
            return;
        }
        fillChoices(names, notes, true);
        toast("추정 결과예요. 맞는 품목을 골라 주세요");
    }

    /** 후보 칩만 다시 그린다. applyFirst 면 첫 후보로 식품명 등을 채운다. names 는 비어 있지 않아야 함. */
    private void fillChoices(List<String> names, @Nullable List<String> notes, boolean applyFirst) {
        chipsCandidates.removeAllViews();
        for (int i = 0; i < names.size(); i++) {
            String name = names.get(i);
            String note = notes == null ? null : notes.get(i);
            Chip chip = new Chip(requireContext());
            FoodIcons.chip(chip, name, note == null || note.isEmpty() ? name : name + " " + note);
            chip.setCheckable(true);
            chip.setOnClickListener(v -> applyFood(name));
            chipsCandidates.addView(chip);
        }
        chipsCandidates.setVisibility(View.VISIBLE);
        if (applyFirst) {
            ((Chip) chipsCandidates.getChildAt(0)).setChecked(true);
            applyFood(names.get(0));
        }
    }

    /** 품목 이름으로 식품명·소비기한·보관 장소를 채운다. 기한을 이미 읽었으면 기한은 그대로 둔다. */
    private void applyFood(String name) {
        etName.setText(name);
        if (!expiryFixed) {
            expiry = LocalDate.now().plusDays(FoodCatalog.daysFor(name));
            updateExpiryText();
        }
        FoodCatalog.Entry e = FoodCatalog.find(name);
        if (e != null) toggleLocation.check(locationButton(e.location));
    }

    // ---------------- 가격표 ----------------
    private void applyPriceTag(Text text) {
        if (!isAdded()) return;
        Log.d(TAG, "가격표 OCR 원문:\n" + text.getText());   // 파서 보정용 샘플
        // 가격표는 긴 품명을 잘라 인쇄하기도 한다. 잘린 끝을 사전 낱말로 채운 후보를 같이 보여 준다
        List<String> names = FoodCatalog.withCompletions(PriceTagParser.names(toPieces(text)), MAX_NAME_CHOICES);
        showNameChoices(text, names, ScanAiClient.Source.PRICE_TAG,
                "품명을 찾지 못했어요. 가격표를 가까이서 다시 찍어 주세요");
    }

    // ---------------- AI 정리 (Groq) ----------------
    /**
     * 기계 파서 후보를 먼저 보여 주고, AI가 OCR 원문을 정리한 이름이 오면 맨 앞 후보로 바꿔 채운다.
     * 그 사이 사용자가 식품명을 고쳤으면 칩만 바꾸고 입력은 그대로 둔다.
     */
    private void showNameChoices(Text text, List<String> names, ScanAiClient.Source source, String emptyMessage) {
        String raw = text.getText();
        if (!GroqChat.isAvailable() || raw.trim().isEmpty()) {
            showChoices(names, null, emptyMessage);
            return;
        }
        if (!names.isEmpty()) {
            fillChoices(names, null, true);
        } else {
            chipsCandidates.removeAllViews();
            chipsCandidates.setVisibility(View.GONE);
        }
        tilName.setHelperText("✨ AI가 인식한 글자를 정리하는 중…");
        int seq = ++scanSeq;
        String nameAtRequest = currentName();
        ai.cleanProduct(raw, names, source, new ScanAiClient.Callback<ScanAiClient.Product>() {
            @Override
            public void onSuccess(ScanAiClient.Product p) {
                if (isStale(seq)) return;
                List<String> all = new ArrayList<>(), notes = new ArrayList<>();
                all.add(p.name);
                notes.add("✨AI");
                for (String n : p.alternatives) addChoice(all, notes, n);
                for (String n : names) addChoice(all, notes, n);
                while (all.size() > MAX_NAME_CHOICES) {
                    all.remove(all.size() - 1);
                    notes.remove(notes.size() - 1);
                }
                boolean untouched = currentName().equals(nameAtRequest);
                fillChoices(all, notes, untouched);
                // 품목표에 없는 식품은 AI가 고른 보관 장소를 쓴다
                if (untouched && p.location != null && FoodCatalog.find(p.name) == null) {
                    toggleLocation.check(locationButton(p.location));
                }
                tilName.setHelperText("AI가 잡음·오타를 정리했어요 (추정) · 맞는지 확인해 주세요");
            }

            @Override
            public void onError(String message) {
                if (isStale(seq)) return;
                tilName.setHelperText(null);
                if (names.isEmpty()) toast(emptyMessage);
                else toast("AI 정리 실패: " + message + " · 기본 인식 결과를 보여 드려요");
            }
        });
    }

    private static void addChoice(List<String> names, List<String> notes, String name) {
        if (names.contains(name)) return;
        names.add(name);
        notes.add("");
    }

    /** 화면이 없어졌거나 그 뒤에 다시 찍었거나 모드를 바꿨으면 true */
    private boolean isStale(int seq) {
        return seq != scanSeq || !isAdded() || getView() == null;
    }

    private void cancelAi() {
        scanSeq++;
        if (tilName != null) tilName.setHelperText(null);
    }

    private String currentName() {
        return etName.getText() == null ? "" : etName.getText().toString().trim();
    }

    /** ML Kit 결과를 줄 단위 조각(글자 + 위치)으로 바꾼다. */
    private static List<OcrPiece> toPieces(Text text) {
        List<OcrPiece> pieces = new ArrayList<>();
        for (Text.TextBlock block : text.getTextBlocks()) {
            for (Text.Line line : block.getLines()) {
                Rect b = line.getBoundingBox();
                if (b != null) pieces.add(new OcrPiece(line.getText(), b.left, b.top, b.right, b.bottom));
            }
        }
        return pieces;
    }

    // ---------------- 소비기한 ----------------
    private void applyExpiry(Text text) {
        if (!isAdded()) return;
        Log.d(TAG, "소비기한 OCR 원문:\n" + text.getText());   // 파서 보정용 샘플
        List<ExpiryDateParser.Candidate> found = ExpiryDateParser.candidates(toPieces(text), LocalDate.now());
        chipsCandidates.removeAllViews();
        if (found.isEmpty()) {
            chipsCandidates.setVisibility(View.GONE);
            tvResult.setVisibility(View.GONE);
            toast("날짜를 찾지 못했어요. 날짜 부분을 가까이서 다시 찍어 주세요");
            return;
        }
        for (ExpiryDateParser.Candidate c : found) {
            Chip chip = new Chip(requireContext());
            chip.setText("📅 " + UiUtils.formatDate(c.date) + " · " + c.note);
            chip.setCheckable(true);
            chip.setOnClickListener(v -> applyExpiryDate(c));
            chipsCandidates.addView(chip);
        }
        chipsCandidates.setVisibility(View.VISIBLE);
        ((Chip) chipsCandidates.getChildAt(0)).setChecked(true);
        applyExpiryDate(found.get(0));
        applyExpiryStepText();
        // 날짜 후보 칩은 이름 촬영 때 지워지므로, 고를 날짜가 여러 개면 이 단계에 머문다
        if (found.size() == 1) {
            setExpiryStep(ExpiryStep.NAME);
            toast("날짜를 읽었어요. 이제 제품 이름을 찍어 주세요");
        } else {
            toast("맞는 날짜를 고른 뒤 \"다음: 이름\"을 눌러 주세요");
        }
    }

    /** ② 포장지 제품명. 가격표처럼 큰 글자를 품명 후보로 본다. 기한은 ①에서 읽은 그대로 둔다. */
    private void applyExpiryName(Text text) {
        Log.d(TAG, "식품명 OCR 원문:\n" + text.getText());   // 파서 보정용 샘플
        List<String> names = FoodCatalog.withCompletions(PriceTagParser.names(toPieces(text)), MAX_NAME_CHOICES);
        showNameChoices(text, names, ScanAiClient.Source.PACKAGE,
                "이름을 찾지 못했어요. 다시 찍거나 직접 입력해 주세요");
    }

    private void setExpiryStep(ExpiryStep step) {
        expiryStep = step;
        cancelAi();
        chipsCandidates.removeAllViews();
        chipsCandidates.setVisibility(View.GONE);
        if (step == ExpiryStep.DATE) {
            expiryFixed = false;
            tvResult.setVisibility(View.GONE);
        }
        applyModeText();
    }

    /** 단계 표시줄: 지금 단계, "날짜 다시"(② 단계에서만), 오른쪽 버튼(① → 다음/날짜 직접 입력, ② → 이름 직접 입력) */
    private void applyExpiryStepText() {
        if (expiryStep == ExpiryStep.DATE) {
            tvExpiryStep.setText("① 날짜 촬영 → ② 이름 촬영");
            btnExpiryRedo.setVisibility(View.GONE);
            btnExpirySkip.setText(expiryFixed ? "다음: 이름" : "날짜 직접 입력");
        } else {
            tvExpiryStep.setText("① 날짜 ✓ → ② 이름 촬영");
            btnExpiryRedo.setVisibility(View.VISIBLE);
            btnExpirySkip.setText("이름 직접 입력");
        }
    }

    /** ①: 날짜를 정했으면 ②로, 아니면 날짜 선택창. ②: 식품명 칸에 바로 입력. */
    private void onExpirySideButton() {
        if (expiryStep == ExpiryStep.DATE) {
            if (expiryFixed) setExpiryStep(ExpiryStep.NAME);
            else showDatePicker();
            return;
        }
        etName.requestFocus();
        InputMethodManager imm = (InputMethodManager)
                requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.showSoftInput(etName, InputMethodManager.SHOW_IMPLICIT);
    }

    private void applyExpiryDate(ExpiryDateParser.Candidate c) {
        expiry = c.date;
        expiryFixed = true;
        updateExpiryText();
        String note = c.kind == ExpiryDateParser.Kind.UNLABELED ? "날짜만 보여 기한으로 추정" : c.note;
        showResult("소비기한 (추정): " + ExpiryDateParser.toIso(c.date) + "\n근거: " + note);
    }

    // ---------------- 영수증 ----------------
    private void applyReceipt(Text text) {
        if (!isAdded()) return;
        Log.d(TAG, "영수증 OCR 원문:\n" + text.getText());   // 파서 보정용 샘플
        ReceiptParser.Result result = ReceiptParser.parse(toPieces(text));
        String raw = text.getText();
        if (!GroqChat.isAvailable() || raw.trim().isEmpty()) {
            showReceiptResult(result, false);
            return;
        }
        // 구매일은 기계 파서 값을 쓰고, 품목만 AI가 정리한다
        String dateText = result.date == null ? "찾지 못함 (오늘로 등록)" : UiUtils.formatDate(result.date);
        showResult("구매일 (추정): " + dateText + "\n✨ AI가 품목을 정리하는 중…");
        int seq = ++scanSeq;
        ai.cleanReceipt(raw, result.items, new ScanAiClient.Callback<List<ReceiptParser.Item>>() {
            @Override
            public void onSuccess(List<ReceiptParser.Item> items) {
                if (isStale(seq)) return;
                if (items.isEmpty()) showReceiptResult(result, false);   // AI가 못 찾으면 기계 결과
                else showReceiptResult(new ReceiptParser.Result(items, result.date), true);
            }

            @Override
            public void onError(String message) {
                if (isStale(seq)) return;
                if (!result.items.isEmpty()) toast("AI 정리 실패: " + message + " · 기본 인식 결과를 보여 드려요");
                showReceiptResult(result, false);
            }
        });
    }

    private void showReceiptResult(ReceiptParser.Result result, boolean aiCleaned) {
        String dateText = result.date == null ? "찾지 못함 (오늘로 등록)" : UiUtils.formatDate(result.date);
        showResult("구매일 (추정): " + dateText + "\n품목 " + result.items.size() + "개 ("
                + (aiCleaned ? "AI 정리·추정" : "추정") + ")");
        if (result.items.isEmpty()) {
            toast("품목을 찾지 못했어요. 영수증이 잘 보이게 다시 찍어 주세요");
            return;
        }
        showReceiptDialog(result, aiCleaned);
    }

    /**
     * 영수증 품목 확인 창. 품목마다 체크·이름(고칠 수 있음)·수량을 보여 준다.
     * 영수증은 긴 품명을 칸 길이에서 잘라 인쇄하므로("갓잡은싱싱한고등어" → "갓잡은싱싱한고"),
     * 끝이 잘린 이름은 사전 낱말로 채우거나(확실할 때) 채울 낱말을 칩으로 고르게 한다.
     * 품목마다 추정 기한을 보여 주고 눌러서 고치게 한다. 영수증에는 기한이 없으므로
     * 기한 표시 없는 농·수산물만 권장 일수를 그대로 쓰고, 포장 품목·모르는 품목은 포장지 기한 확인을 요청한다.
     */
    private void showReceiptDialog(ReceiptParser.Result result, boolean aiCleaned) {
        List<ReceiptParser.Item> items = result.items;
        LocalDate bought = result.date != null ? result.date : LocalDate.now();
        Context ctx = requireContext();
        LinearLayout list = new LinearLayout(ctx);
        list.setOrientation(LinearLayout.VERTICAL);
        int pad = UiUtils.dp(ctx, 16);
        list.setPadding(pad, UiUtils.dp(ctx, 8), pad, 0);
        List<ReceiptRow> rows = new ArrayList<>();
        LayoutInflater inflater = LayoutInflater.from(ctx);
        for (ReceiptParser.Item item : items) {
            View row = inflater.inflate(R.layout.item_receipt_row, list, false);
            rows.add(bindReceiptRow(row, item, bought));
            list.addView(row);
        }
        ScrollView scroll = new ScrollView(ctx);
        scroll.addView(list);

        new MaterialAlertDialogBuilder(ctx)
                .setTitle(aiCleaned ? "영수증에서 찾은 품목 (AI 정리·추정)" : "영수증에서 찾은 품목 (추정)")
                .setView(scroll)
                .setNegativeButton("취소", null)
                .setPositiveButton("등록", (d, w) -> {
                    int count = 0, unchecked = 0;
                    for (int i = 0; i < rows.size(); i++) {
                        ReceiptRow r = rows.get(i);
                        String name = r.name();
                        if (!r.check.isChecked() || name.isEmpty()) continue;
                        addFood(name, items.get(i).quantity, bought, r.expiry, null);
                        count++;
                        if (r.needsCheck()) unchecked++;
                    }
                    toast(unchecked > 0
                            ? count + "개 등록했어요. 포장 품목 " + unchecked + "개는 포장지 기한을 확인해 주세요"
                            : count + "개 품목을 냉장고에 등록했어요");
                    if (count > 0) ((MainActivity) requireActivity()).switchTab(R.id.nav_home);
                })
                .show();
    }

    /** 영수증 확인 창 한 줄의 상태: 이름, 추정 기한, 사용자가 기한을 직접 골랐는지. */
    private final class ReceiptRow {
        final CheckBox check;
        final EditText etName;
        final TextView tvExpiry;
        final LocalDate bought;
        LocalDate expiry;
        boolean userPicked;

        ReceiptRow(View row, LocalDate bought) {
            check = row.findViewById(R.id.cb_use);
            etName = row.findViewById(R.id.et_name);
            tvExpiry = row.findViewById(R.id.tv_expiry);
            this.bought = bought;
            tvExpiry.setOnClickListener(v -> pickDate());
        }

        String name() {
            return String.valueOf(etName.getText()).trim();
        }

        /** 포장지 기한을 아직 확인하지 않은 포장·모르는 품목인가 */
        boolean needsCheck() {
            return !userPicked && !FoodCatalog.hasTrustedDays(name());
        }

        /** 이름이 바뀌면 기한을 다시 추정한다(직접 고른 기한은 유지). */
        void refresh() {
            String name = name();
            if (!userPicked) expiry = bought.plusDays(FoodCatalog.daysFor(name));
            String date = UiUtils.formatDate(expiry);
            int color;
            String text;
            if (userPicked) {
                text = "기한 " + date + " · 직접 입력";
                color = R.color.text_secondary;
            } else if (FoodCatalog.hasTrustedDays(name)) {
                text = "기한 " + date + " · 권장 보관 " + FoodCatalog.daysFor(name) + "일 ("
                        + FoodCatalog.daysSource(name) + ")";
                color = R.color.green_dark;
            } else {
                text = "기한 " + date + " (임시) · 눌러서 포장지 기한 입력";
                color = R.color.amber;
            }
            tvExpiry.setText(text);
            tvExpiry.setTextColor(ContextCompat.getColor(requireContext(), color));
        }

        private void pickDate() {
            new DatePickerDialog(requireContext(), (picker, y, m, d) -> {
                expiry = LocalDate.of(y, m + 1, d);
                userPicked = true;
                refresh();
            }, expiry.getYear(), expiry.getMonthValue() - 1, expiry.getDayOfMonth()).show();
        }
    }

    /** 영수증 한 줄. 이름을 고치면 아이콘과 추정 기한도 바로 바뀐다. */
    private ReceiptRow bindReceiptRow(View row, ReceiptParser.Item item, LocalDate bought) {
        TextView icon = row.findViewById(R.id.tv_emoji);
        EditText et = row.findViewById(R.id.et_name);
        TextView fixHint = row.findViewById(R.id.tv_fix);
        ChipGroup fixChips = row.findViewById(R.id.chips_fix);
        ((TextView) row.findViewById(R.id.tv_qty)).setText("× " + item.quantity);
        ReceiptRow r = new ReceiptRow(row, bought);

        List<FoodCatalog.Completion> fixes = FoodCatalog.completions(item.name);
        boolean sure = fixes.size() == 1 && fixes.get(0).sure;
        et.setText(sure ? fixes.get(0).name : item.name);
        FoodIcons.show(icon, String.valueOf(et.getText()), null);
        r.refresh();
        et.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                FoodIcons.show(icon, s.toString(), null);
                r.refresh();
            }
        });

        if (sure) {
            fixHint.setText("잘린 이름을 채웠어요 (영수증: " + item.name + ")");
            fixHint.setVisibility(View.VISIBLE);
        } else if (!fixes.isEmpty()) {
            fixHint.setText("이름 끝이 잘렸나요? 맞는 걸 누르면 채워요");
            fixHint.setVisibility(View.VISIBLE);
            for (FoodCatalog.Completion c : fixes) {
                Chip chip = new Chip(requireContext());
                FoodIcons.chip(chip, c.word, c.word);
                chip.setOnClickListener(v -> {
                    et.setText(c.name);
                    et.setSelection(et.length());
                });
                fixChips.addView(chip);
            }
            fixChips.setVisibility(View.VISIBLE);
        }
        return r;
    }

    private void showResult(String text) {
        tvResult.setText(text);
        tvResult.setVisibility(View.VISIBLE);
    }

    // ---------------- 입력/등록 ----------------
    private void showDatePicker() {
        new DatePickerDialog(requireContext(), (picker, y, m, d) -> {
            expiry = LocalDate.of(y, m + 1, d);
            expiryFixed = true;
            updateExpiryText();
            if (mode == Mode.EXPIRY && expiryStep == ExpiryStep.DATE) setExpiryStep(ExpiryStep.NAME);
        }, expiry.getYear(), expiry.getMonthValue() - 1, expiry.getDayOfMonth()).show();
    }

    private void updateExpiryText() {
        etExpiry.setText(UiUtils.formatDate(expiry));
        tilExpiry.setHelperText(expiryHint());
    }

    /** 기한 칸 아래 안내: 품목표 일수로 정한 기한이면 근거를 보여 준다. 읽었거나 직접 고른 기한이면 없음. */
    @Nullable
    private String expiryHint() {
        if (expiryFixed) return null;
        String name = etName.getText() == null ? "" : etName.getText().toString().trim();
        if (name.isEmpty()) return null;
        if (FoodCatalog.hasTrustedDays(name)) {
            return "권장 보관 " + FoodCatalog.daysFor(name) + "일 (" + FoodCatalog.daysSource(name) + ")";
        }
        return "포장지 소비기한을 확인해 주세요 (임시 " + FoodCatalog.daysFor(name) + "일)";
    }

    private void register() {
        String name = etName.getText() == null ? "" : etName.getText().toString().trim();
        if (name.isEmpty()) {
            etName.setError("식품명을 입력하세요");
            return;
        }
        int quantity = 1;
        try {
            quantity = Integer.parseInt(String.valueOf(etQuantity.getText()));
        } catch (NumberFormatException ignored) { }

        addFood(name, quantity, LocalDate.now(), expiry, locationText());
        expiryFixed = false;
        cancelAi();
        if (mode == Mode.EXPIRY) setExpiryStep(ExpiryStep.DATE);
        toast("냉장고에 등록했어요");
        ((MainActivity) requireActivity()).switchTab(R.id.nav_home);
    }

    /** expiry·location 이 null 이면 품목표 기본값(없으면 7일, 냉장실)을 쓴다. */
    private void addFood(String name, int quantity, LocalDate registered,
                         @Nullable LocalDate expiryDate, @Nullable String location) {
        FoodCatalog.Entry e = FoodCatalog.find(name);
        if (expiryDate == null) expiryDate = registered.plusDays(FoodCatalog.daysFor(name));
        if (location == null) location = e != null ? e.location : "냉장실";
        FoodItem item = new FoodItem(UUID.randomUUID().toString(), name, FoodCatalog.emojiFor(name),
                location, quantity, registered, expiryDate);
        item.status = statusText();
        FoodRepository.get().addFood(item);   // 화면 반영 + Firestore 저장 (로그인 시)
    }

    private int locationButton(String location) {
        if ("냉동실".equals(location)) return R.id.btn_loc_freezer;
        if ("실온".equals(location)) return R.id.btn_loc_room;
        return R.id.btn_loc_fridge;
    }

    private String locationText() {
        int id = toggleLocation.getCheckedButtonId();
        if (id == R.id.btn_loc_freezer) return "냉동실";
        if (id == R.id.btn_loc_room) return "실온";
        return "냉장실";
    }

    private String statusText() {
        int id = chipsStatus.getCheckedChipId();
        if (id == R.id.chip_aging) return "숙성 중";
        if (id == R.id.chip_warn) return "주의";
        return "양호";
    }

    private void toast(String msg) {
        if (isAdded()) Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
    }
}
