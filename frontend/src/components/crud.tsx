import { useMutation, useQueryClient } from '@tanstack/react-query';
import { App, Form, Modal, Popconfirm, Switch } from 'antd';
import type { FormInstance } from 'antd';
import { useState, type ReactNode } from 'react';
import { errorMessage } from '../api/client';

/** Modal-form state for create/edit screens. `editing` is null for "create". */
export function useEditor<T extends { id: number }>(queryKeys: unknown[][], save: (values: any, editing: T | null) => Promise<unknown>) {
  const qc = useQueryClient();
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<T | null>(null);
  const mutation = useMutation({
    mutationFn: (values: any) => save(values, editing),
    onSuccess: () => {
      message.success(editing ? 'Saved' : 'Created');
      setOpen(false);
      queryKeys.forEach((k) => qc.invalidateQueries({ queryKey: k }));
    },
    onError: (e) => message.error(errorMessage(e)),
  });
  return {
    form, open, editing, saving: mutation.isPending,
    create: (defaults?: object) => { setEditing(null); form.resetFields(); if (defaults) form.setFieldsValue(defaults); setOpen(true); },
    edit: (item: T, values?: object) => { setEditing(item); form.resetFields(); form.setFieldsValue(values ?? item); setOpen(true); },
    close: () => setOpen(false),
    submit: () => form.validateFields().then((v) => mutation.mutate(v)),
  };
}

export function EditorModal({ editor, title, children, width }: {
  editor: { form: FormInstance; open: boolean; editing: unknown; saving: boolean; close: () => void; submit: () => void };
  title: string; children: ReactNode; width?: number;
}) {
  return (
    <Modal open={editor.open} title={`${editor.editing ? 'Edit' : 'New'} ${title}`} onCancel={editor.close}
      onOk={editor.submit} confirmLoading={editor.saving} okText={editor.editing ? 'Save' : 'Create'} width={width} destroyOnClose>
      <Form form={editor.form} layout="vertical" preserve={false}>{children}</Form>
    </Modal>
  );
}

/** Activate/deactivate switch with confirmation on deactivation. */
export function ActiveSwitch({ active, onChange, what }: { active: boolean; onChange: (v: boolean) => Promise<unknown>; what: string }) {
  const qc = useQueryClient();
  const { message } = App.useApp();
  const m = useMutation({
    mutationFn: onChange,
    onSuccess: () => qc.invalidateQueries(),
    onError: (e) => message.error(errorMessage(e)),
  });
  if (!active) return <Switch size="small" checked={false} loading={m.isPending} onChange={() => m.mutate(true)} />;
  return (
    <Popconfirm title={`Deactivate this ${what}?`} onConfirm={() => m.mutate(false)} okButtonProps={{ danger: true }}>
      <Switch size="small" checked loading={m.isPending} />
    </Popconfirm>
  );
}
