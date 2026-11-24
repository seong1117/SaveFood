package com.savefood.app.ui.onboarding;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.tabs.TabLayoutMediator;
import com.savefood.app.R;
import com.savefood.app.auth.AuthHelper;
import com.savefood.app.data.UserPrefs;

/**
 * 앱 소개 + 취향 등록 (소개 4장 → 자주 먹는 식품 → 자주 해 먹는 요리 유형).
 *
 * - 회원가입 직후(EXTRA_FROM_SIGNUP): 끝나면 메인으로 이동. "건너뛰기"도 완료로 기록해 다시 묻지 않는다.
 * - 설정에서 열었을 때: 끝나면 그냥 닫힘. EXTRA_START_PAGE 로 바로 고르기 페이지에서 시작할 수 있다.
 * 결과는 UserPrefs 에 저장된다 (기기 + Firestore).
 */
public class OnboardingActivity extends AppCompatActivity {

    public static final String EXTRA_FROM_SIGNUP = "from_signup";
    /** 시작 페이지. 취향만 다시 고를 때 OnboardingActivity.START_PREFERENCES 를 넘긴다 */
    public static final String EXTRA_START_PAGE = "start_page";
    public static final int START_PREFERENCES = OnboardingFlow.PAGE_FOODS;

    private final OnboardingSelection foods = new OnboardingSelection();
    private final OnboardingSelection types = new OnboardingSelection();

    private boolean fromSignup;
    private ViewPager2 pager;
    private MaterialButton btnNext;
    private TextView btnSkip;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);

        fromSignup = getIntent().getBooleanExtra(EXTRA_FROM_SIGNUP, false);

        // 이미 고른 취향이 있으면(설정에서 다시 열었을 때) 선택된 상태로 보여준다
        UserPrefs prefs = UserPrefs.get(this);
        foods.addAll(prefs.favoriteFoods());
        types.addAll(prefs.recipeTypes());

        pager = findViewById(R.id.pager);
        btnNext = findViewById(R.id.btn_next);
        btnSkip = findViewById(R.id.btn_skip);
        TabLayout dots = findViewById(R.id.dots);

        pager.setAdapter(new OnboardingAdapter(foods, types));
        new TabLayoutMediator(dots, pager, (tab, position) -> { }).attach();
        pager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                updateButtons(position);
            }
        });

        btnNext.setOnClickListener(v -> {
            int page = pager.getCurrentItem();
            if (OnboardingFlow.isLast(page)) complete(true);
            else pager.setCurrentItem(page + 1);
        });
        btnSkip.setOnClickListener(v -> complete(fromSignup));

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                int page = pager.getCurrentItem();
                if (page > 0) pager.setCurrentItem(page - 1);
                else complete(fromSignup);
            }
        });

        int start = OnboardingFlow.clampStart(getIntent().getIntExtra(EXTRA_START_PAGE, 0));
        if (start > 0) pager.setCurrentItem(start, false);
        updateButtons(start);
    }

    private void updateButtons(int page) {
        btnNext.setText(OnboardingFlow.nextLabel(page, fromSignup));
        btnSkip.setText(OnboardingFlow.skipLabel(fromSignup));
        btnSkip.setVisibility(OnboardingFlow.showSkip(page) ? View.VISIBLE : View.INVISIBLE);
    }

    /**
     * @param save true 면 지금까지 고른 취향을 저장(선택이 비어 있어도 "완료"로 기록)
     */
    private void complete(boolean save) {
        if (save) UserPrefs.get(this).save(foods.list(), types.list());
        if (fromSignup) {
            AuthHelper.openMain(this);
        } else {
            if (save) Toast.makeText(this, "저장했어요", Toast.LENGTH_SHORT).show();
            finish();
        }
    }
}
