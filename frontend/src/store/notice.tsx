import { createSlice, type PayloadAction } from '@reduxjs/toolkit';

type NoticeType = {
  message: string,
  to?: '/home' | '/login', // 안내와 함께 이동할 화면. 없으면 지금 화면에 띄운다
};

const noticeSlice = createSlice({
  name: 'notice',
  initialState: { current: null } as { current: NoticeType | null },
  reducers: {
    show(state, action: PayloadAction<NoticeType>) {
      state.current = action.payload;
    },
    close(state) {
      state.current = null;
    },
  },
});

export const noticeActions = noticeSlice.actions;

export default noticeSlice.reducer;
